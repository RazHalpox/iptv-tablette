import AVFoundation
import LunarCommun
import MobileVLCKit
import UIKit

/// VLC : lit presque tout (mkv, avi, MPEG-TS…) et corrige les images entrelacées.
final class LecteurVLC: NSObject, LecteurNatif, VLCMediaPlayerDelegate {
    /// VLC reste ouvert entre deux vidéos : la suivante démarre plus vite. Un par aspect de sous-titres.
    private static var ouverts: [String: VLCLibrary] = [:]
    /// Lecteurs arrêtés, gardés le temps que VLC ait vraiment fini.
    private static var adieux: [VLCMediaPlayer] = []

    private let reglages: ReglagesNatifs
    private let ecoute: EcouteNative
    private let toile = UIView()
    private let player: VLCMediaPlayer
    private var horloge: Timer?

    private var adresse = ""
    private var pretDit = false
    private var finDite = false
    private var veutJouer = false
    private var ferme = false
    private var joueDit = false
    private var tamponDit = true
    private var tailleDite = CGSize.zero
    private var nombrePistes = 0
    private var niveau: Float = 1
    private var decalage: Int32
    private var format: Int32 = 0
    private var formatPose = ""

    // Position annoncée par VLC, et depuis quand
    private var temps: Int64 = 0
    private var tempsA = CACurrentMediaTime()
    private var bougeA = CACurrentMediaTime()
    // Dernier saut : juste après, VLC annonce parfois encore l'ancienne position
    private var but: Int64 = -1
    private var butA = 0.0

    init(_ reglages: ReglagesNatifs, _ ecoute: EcouteNative) {
        self.reglages = reglages
        self.ecoute = ecoute
        decalage = reglages.decalageSon
        let options = Self.options(reglages.style)
        let cle = options.joined(separator: " ")
        if let l = Self.ouverts[cle] {
            player = VLCMediaPlayer(library: l)
        } else {
            VLCLibrary.sharedEventsConfiguration = VLCEventsLegacyConfiguration() // annonces sur le fil de l'écran
            player = VLCMediaPlayer(options: options)
            Self.ouverts[cle] = player.libraryInstance
        }
        if ProcessInfo.processInfo.environment["LUNAR_VLC_JOURNAL"] != nil { // tout ce que dit VLC, pour chercher une panne
            let j = VLCConsoleLogger()
            j.level = .debug
            player.libraryInstance.loggers = [j]
        }
        super.init()
        toile.backgroundColor = .black
        toile.isUserInteractionEnabled = false
        toile.clipsToBounds = true
        player.drawable = toile
        player.delegate = self
        player.setDeinterlaceFilter(reglages.desentrelacement == 2 ? "yadif2x" : reglages.desentrelacement == 1 ? "yadif" : nil)
        let h = Timer(timeInterval: 0.25, repeats: true) { [weak self] _ in self?.regarder() }
        RunLoop.main.add(h, forMode: .common)
        horloge = h
    }

    private static func options(_ s: StyleNatif) -> [String] {
        var o = [
            "--freetype-rel-fontsize=\([18, 16, 13, 11, 8][Int(max(0, min(4, s.taille)))])",
            "--freetype-color=\([0xFFFFFF, 0xFFE14D, 0x6FE7FF][Int(max(0, min(2, s.couleur)))])",
            "--freetype-background-opacity=\([0, 140, 255][Int(max(0, min(2, s.fond)))])",
            "--freetype-background-color=0",
            "--freetype-outline-thickness=\(s.contour == 0 ? 4 : 0)",
            "--freetype-shadow-opacity=\(s.contour == 1 ? 160 : 0)",
        ]
        if s.gras { o.append("--freetype-bold") }
        return o
    }

    var vue: UIView { toile }

    // MARK: Lecture

    func charger(adresse: String, debut: Int64) {
        guard !ferme else { return }
        self.adresse = adresse
        ouvrir(debut)
    }

    private func ouvrir(_ debut: Int64) {
        guard let url = OkHttpKt.adresseWeb(s: adresse) ?? URL(string: adresse) else {
            ecoute.erreur(message: "Adresse incorrecte.", reseau: false, rien: false)
            return
        }
        try? AVAudioSession.sharedInstance().setActive(true)
        pretDit = false
        finDite = false
        veutJouer = true
        tamponDit = true
        tailleDite = .zero
        nombrePistes = 0
        but = -1
        temps = debut
        tempsA = CACurrentMediaTime()
        bougeA = tempsA
        let m = VLCMedia(url: url)
        m.addOption(":network-caching=\([1000, 2000, 5000][Int(max(0, min(2, reglages.tampon)))])")
        m.addOption(":http-reconnect")
        m.addOption(":http-user-agent=\(reglages.agent)")
        if !reglages.puceVideo { m.addOption(":no-videotoolbox"); m.addOption(":avcodec-hw=none") }
        if debut > 0 { m.addOption(":start-time=\(Double(debut) / 1000)") }
        player.media = m
        player.play()
    }

    func jouer() {
        veutJouer = true
        if player.media == nil { if !ferme, !adresse.isEmpty { ouvrir(temps) } } else { player.play() }
    }

    func suspendre() {
        veutJouer = false
        if player.isPlaying { player.pause() }
    }

    func arreter() {
        veutJouer = false
        player.stop()
        player.media = nil
        dire(joue: false)
    }

    func relancer() {
        guard !ferme, !adresse.isEmpty else { return }
        player.stop()
        player.media = nil
        ouvrir(0)
    }

    func aller(ms: Int64) {
        but = ms
        butA = CACurrentMediaTime()
        temps = ms
        tempsA = butA
        player.time = VLCTime(int: Int32(clamping: ms))
    }

    // MARK: Ce que raconte VLC

    func mediaPlayerStateChanged(_ n: Notification) {
        guard !ferme, player.media != nil else { return }
        switch player.state {
        case .playing:
            // VLC oublie le volume et le décalage du son à chaque nouvelle vidéo
            volume(v: niveau)
            if decalage != 0 { player.currentAudioPlaybackDelay = Int(decalage) * 1000 }
            if !veutJouer { player.pause() }
        case .ended:
            guard !finDite else { return }
            finDite = true
            dire(joue: false)
            ecoute.fini()
        case .error:
            dire(joue: false)
            ecoute.erreur(message: "VLC n'a pas pu lire ce flux.", reseau: false, rien: false)
        case .esAdded:
            ecoute.pistes()
        default:
            break
        }
        regarder()
    }

    func mediaPlayerTimeChanged(_ n: Notification) {
        guard !ferme, player.media != nil else { return }
        let t = player.time.value?.int64Value ?? 0
        let maintenant = CACurrentMediaTime()
        if but >= 0 {
            let arrive = abs(t - but) < 4000
            if !arrive, maintenant - butA < 3 { return }
            but = -1
        }
        if t != temps { bougeA = maintenant }
        temps = t
        tempsA = maintenant
        regarder()
    }

    private func dire(joue: Bool) {
        if joue != joueDit {
            joueDit = joue
            ecoute.joue(oui: joue)
        }
    }

    private func direTaille() {
        if tailleDite.height > 0 { ecoute.taille(largeur: largeurImage(), hauteur: hauteurImage()) }
    }

    /// Quatre fois par seconde : où en est la lecture ?
    private func regarder() {
        guard !ferme, let m = player.media else { return }
        let joue = player.isPlaying
        dire(joue: joue)
        let taille = player.videoSize
        if taille.height > 0, taille != tailleDite {
            tailleDite = taille
            formatPose = ""
            if pretDit { direTaille() }
        }
        poserFormat()
        let nombre = Int(player.numberOfAudioTracks) + Int(player.numberOfSubtitlesTracks)
        if nombre != nombrePistes {
            nombrePistes = nombre
            ecoute.pistes()
        }
        if !pretDit {
            // Prêt à la première image, ou dès que le son avance s'il n'y a pas d'image (radio)
            let images = m.statistics.displayedPictures
            if images > 0 || (joue && temps > 1500 && player.numberOfVideoTracks <= 0) {
                pretDit = true
                tamponDit = false
                ecoute.pret()
                direTaille()
                // L'écran applique d'abord la langue préférée du son, puis celle des sous-titres, chaque fois à l'annonce des pistes
                for t in [0.8, 2.0] { DispatchQueue.main.asyncAfter(deadline: .now() + t) { [weak self] in if let self, !self.ferme { self.ecoute.pistes() } } }
            }
            return
        }
        // L'heure n'avance plus : le flux ne suit pas
        let attend = joue && veutJouer && CACurrentMediaTime() - bougeA > 1.5
        if attend != tamponDit {
            tamponDit = attend
            ecoute.tampon(enCours: attend)
        }
    }

    func position() -> Int64 {
        guard pretDit, joueDit else { return temps }
        // Entre deux annonces de VLC, l'heure continue d'avancer
        return temps + Int64(min(0.5, max(0, CACurrentMediaTime() - tempsA)) * 1000)
    }

    func duree() -> Int64 { Int64(max(0, player.media?.length.intValue ?? 0)) }
    func enLecture() -> Bool { player.isPlaying }
    func largeurImage() -> Int32 { Int32(tailleDite.width) }
    func hauteurImage() -> Int32 { Int32(tailleDite.height) }
    func sansImage() -> Bool { false }

    func volume(v: Float) {
        niveau = v
        player.audio?.volume = Int32((v * 100).rounded())
    }

    func decalerSon(ms: Int32) {
        decalage = ms
        if pretDit { player.currentAudioPlaybackDelay = Int(ms) * 1000 }
    }

    // MARK: Pistes

    private var infosPistes: [[String: Any]] { (player.media?.tracksInformation as? [[String: Any]]) ?? [] }

    private func pistes(_ noms: [Any], _ numeros: [Any], _ active: Int32) -> [PisteNative] {
        let canaux = infosPistes.reduce(into: [Int: Int]()) { r, p in
            if let i = p[VLCMediaTracksInformationId] as? Int, let c = p[VLCMediaTracksInformationAudioChannelsNumber] as? Int { r[i] = c }
        }
        return zip(noms, numeros).compactMap { nom, numero in
            guard let n = (numero as? NSNumber)?.int32Value, n >= 0 else { return nil } // -1 : « Désactiver »
            return PisteNative(nom: nom as? String ?? "Piste \(n)", id: n, active: n == active, canaux: Int32(canaux[Int(n)] ?? 0))
        }
    }

    func sons() -> [PisteNative] { pistes(player.audioTrackNames, player.audioTrackIndexes, player.currentAudioTrackIndex) }
    func textes() -> [PisteNative] { pistes(player.videoSubTitlesNames, player.videoSubTitlesIndexes, player.currentVideoSubTitleIndex) }
    func choisirSon(id: Int32) { player.currentAudioTrackIndex = id }
    func choisirTexte(id: Int32) { player.currentVideoSubTitleIndex = id }

    // MARK: Présentation

    func presenter(format: Int32, style: StyleNatif, releve: Float) {
        self.format = format
        poserFormat()
    }

    /// 0 : image entière, 1 : étirée à l'écran, 2 : zoom (bords coupés).
    private func poserFormat() {
        let t = toile.bounds.size
        guard t.width > 1, t.height > 1 else { return }
        let ecran = "\(Int(t.width)):\(Int(t.height))"
        let voulu = "\(format) \(format == 0 ? "" : ecran)"
        guard voulu != formatPose else { return }
        formatPose = voulu
        func poser(_ s: String?, _ f: (UnsafeMutablePointer<CChar>?) -> Void) {
            guard let s, let c = strdup(s) else { return f(nil) }
            f(c)
            free(c)
        }
        poser(format == 1 ? ecran : nil) { player.videoAspectRatio = $0 }
        poser(format == 2 ? ecran : nil) { player.videoCropGeometry = $0 }
    }

    // MARK: Infos

    private var video: [String: Any]? { infosPistes.first { $0[VLCMediaTracksInformationType] as? String == VLCMediaTracksInformationTypeVideo } }

    func codec() -> String {
        guard let c = video?[VLCMediaTracksInformationCodec] as? NSNumber else { return "" }
        let b = withUnsafeBytes(of: c.uint32Value.littleEndian) { Data($0) }
        return String(data: b, encoding: .ascii)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
    }

    func cadence() -> Float {
        guard let n = video?[VLCMediaTracksInformationFrameRate] as? NSNumber, let d = video?[VLCMediaTracksInformationFrameRateDenominator] as? NSNumber, d.floatValue > 0
        else { return 0 }
        return n.floatValue / d.floatValue
    }

    func imagesAffichees() -> Int64 { Int64(player.media?.statistics.displayedPictures ?? 0) }
    func imagesPerdues() -> Int64 { Int64(player.media?.statistics.lostPictures ?? 0) }

    func infos() -> String {
        guard let s = player.media?.statistics else { return "" }
        var l: [String] = []
        let t = player.videoSize
        if t.height > 0 {
            var v = "Vidéo : \(Int(t.width))×\(Int(t.height))"
            if !codec().isEmpty { v += " · \(codec())" }
            if cadence() > 0 { v += " · \(Int(cadence().rounded())) i/s" }
            l.append(v)
        }
        if reglages.desentrelacement > 0 { l.append("Désentrelacement : " + (reglages.desentrelacement == 2 ? "fluide (50 i/s)" : "standard")) }
        l.append("Débit reçu : \(Int(s.demuxBitrate * 8000)) kb/s")
        l.append("Images affichées : \(s.displayedPictures) · perdues : \(s.lostPictures)")
        return l.joined(separator: "\n")
    }

    // MARK: Fin

    func petiteFenetrePossible() -> Bool { false }
    func ouvrirPetiteFenetre() -> Bool { false }

    func fermer() {
        guard !ferme else { return }
        ferme = true
        horloge?.invalidate()
        horloge = nil
        player.delegate = nil
        player.stop()
        // VLC s'arrête à son rythme : le lecteur n'est rendu qu'ensuite
        let p = player
        Self.adieux.append(p)
        DispatchQueue.main.asyncAfter(deadline: .now() + 8) { Self.adieux.removeAll { $0 === p } }
    }
}
