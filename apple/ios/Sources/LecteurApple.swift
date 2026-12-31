import AVFoundation
import AVKit
import LunarCommun
import MediaAccessibility
import UIKit

/// Le lecteur d'Apple (AVPlayer) : HLS et MP4, avec la petite fenêtre et AirPlay.
final class LecteurApple: NSObject, LecteurNatif, AVPictureInPictureControllerDelegate {
    private final class Toile: UIView {
        override class var layerClass: AnyClass { AVPlayerLayer.self }
        var couche: AVPlayerLayer { layer as! AVPlayerLayer }
    }

    private let reglages: ReglagesNatifs
    private let ecoute: EcouteNative
    private let toile = Toile()
    private let player = AVPlayer()
    private var item: AVPlayerItem?
    private var suivis: [NSKeyValueObservation] = []
    private var suivisVideo: [NSKeyValueObservation] = []
    private var avis: [NSObjectProtocol] = []
    private var attenteImage: DispatchWorkItem?
    private var petite: AVPictureInPictureController?

    private var adresse = ""
    private var debut: Int64 = 0
    private var pretDit = false
    private var veutJouer = false
    private var ferme = false
    private var groupeSon: AVMediaSelectionGroup?
    private var groupeTexte: AVMediaSelectionGroup?
    private var style: StyleNatif
    private var releve: Float = 0

    init(_ reglages: ReglagesNatifs, _ ecoute: EcouteNative) {
        self.reglages = reglages
        self.ecoute = ecoute
        style = reglages.style
        super.init()
        toile.backgroundColor = .black
        toile.isUserInteractionEnabled = false
        toile.couche.player = player
        toile.couche.videoGravity = .resizeAspect
        player.allowsExternalPlayback = true
        player.preventsDisplaySleepDuringVideoPlayback = true
        suivis.append(player.observe(\.timeControlStatus) { [weak self] p, _ in
            let s = p.timeControlStatus
            DispatchQueue.main.async {
                guard let self, !self.ferme, self.item != nil else { return }
                self.ecoute.joue(oui: s == .playing)
                if self.pretDit { self.ecoute.tampon(enCours: s == .waitingToPlayAtSpecifiedRate) }
                self.verifier()
            }
        })
        if AVPictureInPictureController.isPictureInPictureSupported() {
            petite = AVPictureInPictureController(playerLayer: toile.couche)
            petite?.delegate = self
            petite?.canStartPictureInPictureAutomaticallyFromInline = reglages.petiteFenetreAuto
        }
    }

    var vue: UIView { toile }

    // MARK: Lecture

    func charger(adresse: String, debut: Int64) {
        guard !ferme else { return }
        self.adresse = adresse
        self.debut = debut
        veutJouer = true
        ouvrir()
    }

    private func ouvrir() {
        vider()
        guard let url = OkHttpKt.adresseWeb(s: adresse) ?? URL(string: adresse) else {
            ecoute.erreur(message: "Adresse incorrecte.", reseau: false, rien: false)
            return
        }
        try? AVAudioSession.sharedInstance().setActive(true)
        let options: [String: Any] = [
            AVURLAssetHTTPUserAgentKey: reglages.agent,
            "AVURLAssetHTTPHeaderFieldsKey": ["User-Agent": reglages.agent],
        ]
        let asset = AVURLAsset(url: url, options: options)
        let i = AVPlayerItem(asset: asset)
        i.preferredForwardBufferDuration = [4, 0, 40][Int(max(0, min(2, reglages.tampon)))]
        i.textStyleRules = regles()
        item = i
        suivisVideo = [
            i.observe(\.status) { [weak self] i, _ in DispatchQueue.main.async { self?.statut(i) } },
            i.observe(\.presentationSize) { [weak self] i, _ in DispatchQueue.main.async { self?.taille(i) } },
        ]
        let c = NotificationCenter.default
        avis = [
            c.addObserver(forName: .AVPlayerItemDidPlayToEndTime, object: i, queue: .main) { [weak self] _ in
                guard let self, !self.ferme else { return }
                self.veutJouer = false
                self.ecoute.fini()
            },
            c.addObserver(forName: .AVPlayerItemFailedToPlayToEndTime, object: i, queue: .main) { [weak self] n in
                self?.echec(n.userInfo?[AVPlayerItemFailedToPlayToEndTimeErrorKey] as? Error)
            },
        ]
        player.replaceCurrentItem(with: i)
        if debut <= 0 { player.play() } // sinon, une fois arrivé au bon endroit
    }

    private func vider() {
        attenteImage?.cancel()
        attenteImage = nil
        suivisVideo.forEach { $0.invalidate() }
        suivisVideo = []
        avis.forEach(NotificationCenter.default.removeObserver)
        avis = []
        pretDit = false
        groupeSon = nil
        groupeTexte = nil
        item = nil
    }

    private func statut(_ i: AVPlayerItem) {
        guard !ferme, i === item else { return }
        switch i.status {
        case .readyToPlay:
            lirePistes(i)
            if debut > 0 {
                let ou = CMTime(value: debut, timescale: 1000)
                debut = 0
                i.seek(to: ou, toleranceBefore: CMTime(value: 2, timescale: 1), toleranceAfter: .zero) { [weak self] _ in
                    DispatchQueue.main.async { if let self, self.veutJouer, i === self.item { self.player.play() } }
                }
            }
            verifier()
        case .failed:
            echec(i.error)
        default:
            break
        }
    }

    private func taille(_ i: AVPlayerItem) {
        guard !ferme, i === item, i.presentationSize.height > 0 else { return }
        ecoute.taille(largeur: Int32(i.presentationSize.width), hauteur: Int32(i.presentationSize.height))
        verifier()
    }

    /// Prêt dès que l'image est là. Du son sans image au bout de 4 secondes : une radio, ou une image que ce lecteur ne sait pas lire.
    private func verifier() {
        guard !ferme, !pretDit, let i = item, i.status == .readyToPlay else { return }
        if i.presentationSize.height > 0 {
            annoncerPret()
        } else if player.timeControlStatus == .playing, attenteImage == nil {
            let a = DispatchWorkItem { [weak self] in
                guard let self, i === self.item, !self.pretDit else { return }
                self.annoncerPret()
            }
            attenteImage = a
            DispatchQueue.main.asyncAfter(deadline: .now() + 4, execute: a)
        }
    }

    private func annoncerPret() {
        attenteImage?.cancel()
        pretDit = true
        ecoute.pret()
        ecoute.joue(oui: player.timeControlStatus == .playing)
    }

    private func echec(_ e: Error?) {
        guard !ferme, item != nil else { return }
        let (message, reseau, rien) = Self.traduire(e)
        vider()
        player.replaceCurrentItem(with: nil)
        ecoute.erreur(message: message, reseau: reseau, rien: rien)
    }

    func jouer() {
        veutJouer = true
        if item == nil { if !ferme, !adresse.isEmpty { ouvrir() } } else { player.play() }
    }

    func suspendre() {
        veutJouer = false
        player.pause()
    }

    func arreter() {
        veutJouer = false
        vider()
        player.replaceCurrentItem(with: nil)
        ecoute.joue(oui: false)
    }

    func relancer() {
        guard !ferme, !adresse.isEmpty else { return }
        veutJouer = true
        ouvrir()
    }

    func aller(ms: Int64) {
        guard let i = item else { return }
        if i.status != .readyToPlay { debut = ms; return }
        // Un peu de souplesse : aller à l'image exacte ferait attendre plus longtemps
        let marge = CMTime(value: 1, timescale: 1)
        i.seek(to: CMTime(value: ms, timescale: 1000), toleranceBefore: marge, toleranceAfter: marge, completionHandler: nil)
    }

    private static func ms(_ t: CMTime) -> Int64 { t.isNumeric ? Int64(t.seconds * 1000) : 0 }
    func position() -> Int64 { item == nil || (item?.status != .readyToPlay && debut > 0) ? debut : Self.ms(player.currentTime()) }
    func duree() -> Int64 { item.map { Self.ms($0.duration) } ?? 0 }
    func enLecture() -> Bool { player.timeControlStatus == .playing }
    func largeurImage() -> Int32 { Int32(item?.presentationSize.width ?? 0) }
    func hauteurImage() -> Int32 { Int32(item?.presentationSize.height ?? 0) }
    func sansImage() -> Bool { pretDit && (item?.presentationSize.height ?? 0) == 0 }
    func volume(v: Float) { player.volume = v }
    func decalerSon(ms: Int32) {}

    // MARK: Pistes

    private func lirePistes(_ i: AVPlayerItem) {
        Task { @MainActor [weak self] in
            let son = try? await i.asset.loadMediaSelectionGroup(for: .audible)
            let texte = try? await i.asset.loadMediaSelectionGroup(for: .legible)
            guard let self, i === self.item else { return }
            self.groupeSon = son
            self.groupeTexte = texte
            self.ecoute.pistes()
            // L'écran applique d'abord la langue préférée du son, puis celle des sous-titres, chaque fois à l'annonce des pistes
            for t in [0.8, 2.0] { DispatchQueue.main.asyncAfter(deadline: .now() + t) { if !self.ferme, i === self.item { self.ecoute.pistes() } } }
        }
    }

    private func pistes(_ g: AVMediaSelectionGroup?) -> [PisteNative] {
        guard let g, let i = item else { return [] }
        let active = i.currentMediaSelection.selectedMediaOption(in: g)
        let francais = Locale(identifier: "fr_FR")
        return g.options.enumerated().map { n, o in
            PisteNative(nom: o.displayName(with: francais).capitalized(with: francais), id: Int32(n), active: o == active, canaux: 0)
        }
    }

    func sons() -> [PisteNative] { pistes(groupeSon) }
    func textes() -> [PisteNative] { pistes(groupeTexte) }

    func choisirSon(id: Int32) {
        if let g = groupeSon, g.options.indices.contains(Int(id)) { item?.select(g.options[Int(id)], in: g) }
    }

    func choisirTexte(id: Int32) {
        guard let g = groupeTexte else { return }
        item?.select(g.options.indices.contains(Int(id)) ? g.options[Int(id)] : nil, in: g)
    }

    // MARK: Présentation

    func presenter(format: Int32, style: StyleNatif, releve: Float) {
        toile.couche.videoGravity = format == 1 ? .resize : format == 2 ? .resizeAspectFill : .resizeAspect
        let change = style.taille != self.style.taille || style.couleur != self.style.couleur || style.fond != self.style.fond
            || style.contour != self.style.contour || style.gras != self.style.gras || releve != self.releve
        self.style = style
        self.releve = releve
        if change { item?.textStyleRules = regles() }
    }

    /// Les sous-titres ont l'aspect choisi dans les réglages de l'appli.
    private func regles() -> [AVTextStyleRule]? {
        let couleurs: [[CGFloat]] = [[1, 1, 1, 1], [1, 1, 0.88, 0.30], [1, 0.44, 0.91, 1]]
        var a: [String: Any] = [
            kCMTextMarkupAttribute_RelativeFontSize as String: [80, 100, 125, 150, 190][Int(max(0, min(4, style.taille)))],
            kCMTextMarkupAttribute_ForegroundColorARGB as String: couleurs[Int(max(0, min(2, style.couleur)))],
            kCMTextMarkupAttribute_CharacterBackgroundColorARGB as String: [style.fond == 2 ? 1 : style.fond == 1 ? 0.55 : 0, 0, 0, 0] as [CGFloat],
            kCMTextMarkupAttribute_BackgroundColorARGB as String: [0, 0, 0, 0] as [CGFloat],
            kCMTextMarkupAttribute_CharacterEdgeStyle as String:
                style.contour == 0 ? kCMTextMarkupCharacterEdgeStyle_Uniform : style.contour == 1 ? kCMTextMarkupCharacterEdgeStyle_DropShadow : kCMTextMarkupCharacterEdgeStyle_None,
            kCMTextMarkupAttribute_BoldStyle as String: style.gras,
        ]
        if releve > 0 {
            a[kCMTextMarkupAttribute_OrthogonalLinePositionPercentageRelativeToWritingDirection as String] = max(40, 92 - Double(releve) * 100)
        }
        return AVTextStyleRule(textMarkupAttributes: a).map { [$0] }
    }

    // MARK: Infos

    private var piste: AVPlayerItemTrack? { item?.tracks.first { $0.assetTrack?.mediaType == .video || $0.currentVideoFrameRate > 0 } }

    func codec() -> String {
        guard let d = (piste?.assetTrack?.formatDescriptions as? [CMFormatDescription])?.first else { return "" }
        let c = CMFormatDescriptionGetMediaSubType(d).bigEndian
        let nom = withUnsafeBytes(of: c) { String(bytes: $0, encoding: .ascii) ?? "" }
        return ["avc1": "h264", "avc3": "h264", "hvc1": "hevc", "hev1": "hevc", "dvh1": "hevc Dolby Vision", "dvhe": "hevc Dolby Vision"][nom] ?? nom
    }

    func cadence() -> Float { piste?.currentVideoFrameRate ?? 0 }
    func imagesAffichees() -> Int64 { 0 }
    func imagesPerdues() -> Int64 { Int64(max(0, item?.accessLog()?.events.last?.numberOfDroppedVideoFrames ?? 0)) }

    func infos() -> String {
        var l: [String] = []
        if let i = item, i.presentationSize.height > 0 {
            var v = "Vidéo : \(Int(i.presentationSize.width))×\(Int(i.presentationSize.height))"
            if cadence() > 0 { v += " · \(Int(cadence().rounded())) i/s" }
            if !codec().isEmpty { v += " · \(codec())" }
            l.append(v)
        }
        if let e = item?.accessLog()?.events.last {
            if e.observedBitrate > 0 { l.append("Débit reçu : \(Int(e.observedBitrate / 1000)) kb/s") }
            l.append("Images perdues : \(max(0, e.numberOfDroppedVideoFrames)) · attentes : \(max(0, e.numberOfStalls))")
        }
        return l.joined(separator: "\n")
    }

    // MARK: Petite fenêtre

    func petiteFenetrePossible() -> Bool { petite?.isPictureInPicturePossible == true }

    func ouvrirPetiteFenetre() -> Bool {
        guard let p = petite, p.isPictureInPicturePossible else { return false }
        p.startPictureInPicture()
        return true
    }

    func pictureInPictureControllerWillStartPictureInPicture(_ c: AVPictureInPictureController) { ecoute.petiteFenetre(ouverte: true) }
    func pictureInPictureControllerDidStopPictureInPicture(_ c: AVPictureInPictureController) { ecoute.petiteFenetre(ouverte: false) }
    func pictureInPictureController(_ c: AVPictureInPictureController, failedToStartPictureInPictureWithError e: Error) { ecoute.petiteFenetre(ouverte: false) }
    func pictureInPictureController(_ c: AVPictureInPictureController, restoreUserInterfaceForPictureInPictureStopWithCompletionHandler fini: @escaping (Bool) -> Void) {
        fini(true)
    }

    // MARK: Fin

    func fermer() {
        guard !ferme else { return }
        ferme = true
        petite?.stopPictureInPicture()
        petite?.delegate = nil
        petite = nil
        vider()
        suivis.forEach { $0.invalidate() }
        suivis = []
        player.pause()
        player.replaceCurrentItem(with: nil)
        toile.couche.player = nil
    }

    /// Message clair, et ce qui s'est passé : panne de réseau, ou vidéo que le serveur n'a pas.
    private static func traduire(_ e: Error?) -> (String, Bool, Bool) {
        var chaine: [NSError] = []
        var x = e as NSError?
        while let y = x, chaine.count < 5 {
            chaine.append(y)
            x = y.userInfo[NSUnderlyingErrorKey] as? NSError
        }
        for y in chaine {
            switch (y.domain, y.code) {
            case (NSURLErrorDomain, NSURLErrorFileDoesNotExist), ("CoreMediaErrorDomain", -12938), ("CoreMediaErrorDomain", -16845):
                return ("Cette vidéo est introuvable chez ton fournisseur (404).", false, true)
            case (NSURLErrorDomain, NSURLErrorNoPermissionsToReadFile), (NSURLErrorDomain, NSURLErrorUserAuthenticationRequired),
                 ("CoreMediaErrorDomain", -12660), ("CoreMediaErrorDomain", -12937), ("CoreMediaErrorDomain", -16840):
                return ("Accès refusé par le serveur : abonnement expiré ou trop de connexions en même temps.", false, false)
            case (NSURLErrorDomain, NSURLErrorTimedOut):
                return ("Le serveur met trop de temps à répondre.", true, false)
            case (NSURLErrorDomain, NSURLErrorCannotFindHost), (NSURLErrorDomain, NSURLErrorCannotConnectToHost), (NSURLErrorDomain, NSURLErrorNetworkConnectionLost),
                 (NSURLErrorDomain, NSURLErrorNotConnectedToInternet), (NSURLErrorDomain, NSURLErrorDNSLookupFailed):
                return ("La connexion avec le serveur a été coupée.", true, false)
            default:
                continue
            }
        }
        let code = chaine.last.map { " (\($0.code))" } ?? ""
        return ("Le lecteur Apple ne sait pas lire cette vidéo\(code).", false, false)
    }
}
