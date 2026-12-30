import XCTest

/// Se sert de l'appli comme quelqu'un : tape la playlist au clavier, touche, glisse, et photographie chaque étape.
/// L'iPhone reste debout ; l'iPad est essayé en paysage (le parcours automatique, lui, le garde debout).
final class AuDoigt: XCTestCase {
    private let app = XCUIApplication()
    private var ipad: Bool { UIDevice.current.userInterfaceIdiom == .pad }

    override func setUp() {
        continueAfterFailure = true
    }

    // MARK: Outils

    private func pause(_ s: TimeInterval) { Thread.sleep(forTimeInterval: s) }

    private func photo(_ nom: String, apres s: TimeInterval = 1.5) {
        pause(s)
        let f = "/tmp/photos/\(ipad ? "dp" : "dt")_\(nom).png"
        do {
            try XCUIScreen.main.screenshot().pngRepresentation.write(to: URL(fileURLWithPath: f))
            print("@@ photo \(nom)")
        } catch {
            print("@@ photo \(nom) impossible : \(error)")
        }
    }

    /// Ce qui porte ce texte. [exact] : ce texte et rien d'autre (« Films » et non « Top 10 des films »).
    private func element(_ texte: String, exact: Bool = false) -> XCUIElement {
        let p = exact ? NSPredicate(format: "label == %@", texte)
            : NSPredicate(format: "label CONTAINS[c] %@ OR placeholderValue CONTAINS[c] %@", texte, texte)
        return app.descendants(matching: .any).matching(p).firstMatch
    }

    /// Touche ce qui porte ce texte. [long] : appui long.
    @discardableResult
    private func toucher(_ texte: String, attente: TimeInterval = 8, long: Bool = false, exact: Bool = false) -> Bool {
        let e = element(texte, exact: exact)
        guard e.exists || e.waitForExistence(timeout: attente) else {
            print("@@ introuvable : \(texte)")
            return false
        }
        let c = e.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5))
        if long { c.press(forDuration: 1) } else { c.tap() }
        print("@@ touche \(texte)")
        return true
    }

    /// Fait défiler jusqu'à bien voir ce texte, puis le touche. [x] : où glisser (0 à gauche, 1 à droite).
    @discardableResult
    private func chercher(_ texte: String, x: Double = 0.6, exact: Bool = false) -> Bool {
        for _ in 0..<10 {
            let e = element(texte, exact: exact)
            if e.exists, e.frame.midY > app.frame.height * 0.12, e.frame.midY < app.frame.height * 0.84 { return toucher(texte, exact: exact) }
            let d = app.coordinate(withNormalizedOffset: CGVector(dx: x, dy: 0.72))
            d.press(forDuration: 0.05, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: x, dy: 0.42)))
            pause(0.6)
        }
        print("@@ introuvable, même en défilant : \(texte)")
        return false
    }

    /// Ouvre une rubrique du menu. Sur iPad, il se replie dans la TV et les films : on le rouvre d'abord.
    private func menu(_ surIphone: String, _ surIpad: String? = nil) {
        let nom = ipad ? surIpad ?? surIphone : surIphone
        if ipad, !element(nom, exact: true).exists { toucher("Menu principal", attente: 2, exact: true); pause(1) }
        toucher(nom, exact: true)
    }

    private func toucherEcran(_ x: Double, _ y: Double) { app.coordinate(withNormalizedOffset: CGVector(dx: x, dy: y)).tap() }

    /// Glisse depuis le bord gauche, comme pour revenir en arrière partout sur iPhone.
    private func retour() {
        let d = app.coordinate(withNormalizedOffset: CGVector(dx: 0, dy: 0.55)).withOffset(CGVector(dx: 2, dy: 0))
        d.press(forDuration: 0.05, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.85, dy: 0.55)), withVelocity: .fast, thenHoldForDuration: 0)
        print("@@ geste retour")
        pause(1)
    }

    /// Vrai si une fenêtre (repérée par ce texte) est bien partie. Sinon, la ferme avec son bouton.
    private func partie(_ texte: String, _ quoi: String) {
        let reste = element(texte).exists
        print("@@ \(quoi) : \(reste ? "NON" : "oui")")
        if reste, !toucher("Fermer", attente: 2, exact: true) { toucher("Annuler", attente: 2, exact: true) }
    }

    private func arbre(_ titre: String, _ lignes: Int = 60) {
        print("@@ écran « \(titre) »")
        for l in app.debugDescription.split(separator: "\n").prefix(lignes) { print("   \(l.prefix(200))") }
    }

    // MARK: Parcours

    func testAuDoigt() {
        app.launchArguments = ["-AppleLanguages", "(fr)", "-AppleLocale", "fr_FR"]
        app.launch()
        photo("01_debut", apres: 5)

        // Le formulaire, tapé au clavier : « suivant » passe d'un champ à l'autre, « OK » se connecte
        toucher("Adresse du serveur")
        app.typeText("http://127.0.0.1:8080")
        if !toucher("Continuer", attente: 1, exact: true) { toucher("Continue", attente: 1, exact: true) } // présentation du clavier, la première fois
        photo("02_clavier")
        app.typeText("\n")
        app.typeText("essai\n")
        photo("03_champ_suivant", apres: 0.5)
        app.typeText("secret")
        photo("04_rempli", apres: 0.5)
        app.typeText("\n")
        if element("Plus tard").waitForExistence(timeout: 60) { photo("05_connecte") } else { arbre("connexion") }
        toucher("Plus tard")
        if ipad {
            XCUIDevice.shared.orientation = .landscapeLeft
            pause(2)
        }
        photo("06_accueil", apres: 6)

        // Une chaîne : menu par un appui long, puis lecture avec VLC
        menu("TV", "TV en direct")
        photo("07_direct", apres: 3)
        toucher("Deux FHD", long: true)
        photo("08_menu_chaine")
        retour()
        partie("Options de la chaîne", "le geste retour ferme la fenêtre")
        toucher("Deux FHD")
        photo("09_lecture", apres: 9)
        toucherEcran(0.5, 0.5)
        photo("10_apres_un_appui", apres: 0.7)
        let bas = app.coordinate(withNormalizedOffset: CGVector(dx: 0.8, dy: 0.6))
        bas.press(forDuration: 0.05, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.8, dy: 0.85))) // à droite de l'image : volume
        photo("11_volume", apres: 0.1)
        retour()
        photo("12_retour_liste", apres: 2)

        // Une chaîne en HLS : le lecteur d'Apple, et la petite fenêtre
        chercher("Onze HD", x: ipad ? 0.75 : 0.5)
        photo("13_hls", apres: 8)
        toucherEcran(0.5, 0.5)
        pause(0.7)
        toucherEcran(0.95, ipad ? 0.952 : 0.913) // « ⋮ », tout à droite : les commandes disparaissent trop vite pour le chercher par son nom
        if element("Ouvrir dans un autre lecteur").waitForExistence(timeout: 5) {
            photo("14_plus_de_fonctions")
            if ipad, toucher("Image dans l'image", attente: 3) {
                photo("15_petite_fenetre", apres: 4)
                XCUIDevice.shared.press(.home)
                photo("16_petite_fenetre_accueil", apres: 3)
                app.activate()
                photo("17_petite_fenetre_retour", apres: 3)
            } else if toucher("Minuterie de veille", attente: 3) { // deuxième fenêtre, puis on la ferme en touchant à côté
                photo("15_minuterie")
                toucherEcran(0.12, 0.6)
                pause(1)
                partie("se fermera toute seule", "toucher à côté ferme la fenêtre")
            } else {
                retour()
            }
        }
        retour()
        photo("18_liste", apres: 2)
        // Première fenêtre ouverte après une rotation : elle doit garder son contenu
        toucher("HD", long: true)
        let options = element("Options de la chaîne")
        let complete = options.waitForExistence(timeout: 3) && options.frame.height > 10
        print("@@ fenêtre complète après une rotation : \(complete)")
        if !complete { arbre("menu après rotation", 90) }
        photo("19_menu_apres_rotation")
        retour()

        // Films : fiche, retour, recherche
        menu("Films")
        photo("20_films", apres: 3)
        toucher("Dune")
        photo("21_fiche", apres: 3)
        app.swipeUp()
        photo("22_fiche_bas")
        retour()
        photo("23_retour_films")
        menu("Chercher", "Recherche")
        pause(1)
        toucherEcran(ipad ? 0.6 : 0.4, ipad ? 0.07 : 0.09)
        app.typeText("aven")
        photo("24_recherche", apres: 3)
        app.typeText("\n")

        // Sauvegarde dans un fichier. La fenêtre « Fichiers » appartient à iOS : l'essai ne voit pas ses boutons, il touche « Enregistrer » à sa place
        menu("Réglages")
        pause(1)
        if !ipad, chercher("Enregistrer dans un fichier") {
            photo("30_fichiers", apres: 9)
            toucherEcran(0.81, 0.124)
            print("@@ sauvegarde rangée dans Fichiers : \(element("Sauvegarde enregistrée").waitForExistence(timeout: 12))")
            photo("31_apres_fichiers")
            toucher("Fermer", attente: 2, exact: true)
        }

        // Recevoir les réglages d'un autre appareil, puis lui envoyer les siens (outils/transfert.py joue l'autre appareil)
        if chercher("Recevoir d'un autre appareil") {
            let code = app.descendants(matching: .any).matching(NSPredicate(format: "label MATCHES %@", "[0-9]{3} [0-9]{4}")).firstMatch
            if code.waitForExistence(timeout: 8) {
                let chiffres = code.label
                photo("32_code")
                try? chiffres.write(toFile: "/tmp/photos/code_affiche.txt", atomically: true, encoding: .utf8)
                let arrive = element("Restaurer cette sauvegarde").waitForExistence(timeout: 40)
                print("@@ réglages reçus : \(arrive)")
                photo("33_recu")
                toucher("Restaurer", attente: 3, exact: true)
                photo("34_restaure", apres: 12)
                menu("Réglages")
                if chercher("Envoyer vers un autre appareil") {
                    pause(1.5)
                    app.typeText(String(chiffres.prefix(3)) + "4321")
                    photo("35_code_tape")
                    app.typeText("\n")
                    if !element("C'est envoyé").waitForExistence(timeout: 6) { toucher("Envoyer", attente: 1, exact: true) }
                    print("@@ réglages envoyés : \(element("C'est envoyé").waitForExistence(timeout: 15))")
                    photo("36_envoye")
                    toucher("Fermer", attente: 2, exact: true)
                }
            } else {
                arbre("code absent")
                photo("32_code_absent")
            }
        }

        // Quitter l'appli et y revenir
        XCUIDevice.shared.press(.home)
        pause(2)
        app.activate()
        photo("40_retour_appli", apres: 3)
        print("@@ appli ouverte à la fin : \(app.state == .runningForeground)")
        XCUIDevice.shared.orientation = .portrait
    }
}
