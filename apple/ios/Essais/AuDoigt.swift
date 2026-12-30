import XCTest

/// Se sert de l'appli comme quelqu'un : tape la playlist au clavier, touche, glisse, et photographie chaque étape.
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

    private func element(_ texte: String) -> XCUIElement {
        app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS[c] %@ OR placeholderValue CONTAINS[c] %@", texte, texte)).firstMatch
    }

    /// Touche ce qui porte ce texte. [long] : appui long.
    @discardableResult
    private func toucher(_ texte: String, attente: TimeInterval = 10, long: Bool = false) -> Bool {
        let e = element(texte)
        guard e.waitForExistence(timeout: attente) else {
            print("@@ introuvable : \(texte)")
            return false
        }
        print("@@ touche \(texte) : \(e.elementType.rawValue) \(e.frame)")
        let c = e.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5))
        if long { c.press(forDuration: 1) } else { c.tap() }
        return true
    }

    private func toucherEcran(_ x: Double, _ y: Double) { app.coordinate(withNormalizedOffset: CGVector(dx: x, dy: y)).tap() }

    /// Glisse depuis le bord gauche, comme pour revenir en arrière partout sur iPhone.
    private func retour() {
        let d = app.coordinate(withNormalizedOffset: CGVector(dx: 0, dy: 0.55)).withOffset(CGVector(dx: 2, dy: 0))
        d.press(forDuration: 0.05, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.85, dy: 0.55)), withVelocity: .fast, thenHoldForDuration: 0)
        print("@@ geste retour")
        pause(1)
    }

    private func arbre(_ titre: String, _ lignes: Int = 90) {
        print("@@ écran « \(titre) »")
        for l in app.debugDescription.split(separator: "\n").prefix(lignes) { print("   \(l.prefix(200))") }
    }

    // MARK: Parcours

    func testAuDoigt() {
        app.launchArguments = ["-AppleLanguages", "(fr)", "-AppleLocale", "fr_FR"]
        app.launch()
        photo("01_debut", apres: 5)
        arbre("premier lancement")

        toucher("Adresse du serveur")
        app.typeText("http://127.0.0.1:8080")
        photo("02_clavier")
        toucher("Nom d'utilisateur")
        app.typeText("essai")
        toucher("Mot de passe")
        app.typeText("secret")
        photo("03_rempli")
        app.typeText("\n")
        if !element("Plus tard").waitForExistence(timeout: 15) { toucher("Se connecter") }
        if element("Plus tard").waitForExistence(timeout: 90) { photo("04_connecte") }
        toucher("Plus tard")
        photo("05_accueil", apres: 6)

        // Une chaîne : menu par un appui long, puis lecture
        toucher(ipad ? "TV en direct" : "TV")
        photo("06_direct", apres: 3)
        arbre("TV en direct", 60)
        toucher("Deux FHD", long: true)
        photo("07_menu_chaine")
        retour()
        photo("08_menu_ferme")
        toucher("Deux FHD")
        photo("09_lecture", apres: 10)
        toucherEcran(0.5, 0.5)
        photo("10_apres_un_appui", apres: 1)
        arbre("lecture", 60)
        // Glisser à droite de l'image : volume
        let bas = app.coordinate(withNormalizedOffset: CGVector(dx: 0.8, dy: 0.7))
        bas.press(forDuration: 0.05, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.8, dy: 0.95)))
        photo("11_volume", apres: 0.2)
        retour()
        photo("12_retour_liste", apres: 2)

        // Une chaîne en HLS : le lecteur d'Apple
        toucher("Onze HD")
        photo("13_hls", apres: 10)
        if ipad {
            XCUIDevice.shared.press(.home)
            photo("14_accueil_ipad", apres: 3)
            app.activate()
            pause(3)
        }
        retour()

        // Films : fiche, retour, recherche
        toucher("Films")
        photo("15_films", apres: 3)
        toucher("Dune")
        photo("16_fiche", apres: 3)
        app.swipeUp()
        photo("17_fiche_bas")
        retour()
        photo("18_retour_films")
        toucher(ipad ? "Recherche" : "Chercher")
        pause(1)
        toucherEcran(ipad ? 0.6 : 0.4, ipad ? 0.05 : 0.09)
        app.typeText("aven")
        photo("19_recherche", apres: 3)
        app.typeText("\n")

        // Réglages : sauvegarde (fenêtre « Fichiers »)
        toucher("Réglages")
        pause(1)
        app.swipeUp()
        photo("20_reglages")
        if toucher("Enregistrer une sauvegarde", attente: 4) || toucher("dans un fichier", attente: 4) { photo("21_fichiers", apres: 4) }
        arbre("réglages", 60)

        // Quitter l'appli et y revenir
        XCUIDevice.shared.press(.home)
        pause(2)
        app.activate()
        photo("22_retour_appli", apres: 3)
        print("@@ appli ouverte à la fin : \(app.state == .runningForeground)")
    }
}
