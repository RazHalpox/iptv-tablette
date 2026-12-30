import AVFoundation
import LunarCommun
import UIKit

/// Lunar TV sur iPhone et iPad. Presque toute l'appli est dans LunarCommun (le même code que sur Android) ;
/// ici, il n'y a que la fenêtre et les deux lecteurs vidéo.
@main
final class Lancement: UIResponder, UIApplicationDelegate {
    func application(_ application: UIApplication, didFinishLaunchingWithOptions options: [UIApplication.LaunchOptionsKey: Any]?) -> Bool {
        // Le son sort même si l'iPhone est en mode silencieux, comme dans toutes les applis vidéo
        try? AVAudioSession.sharedInstance().setCategory(.playback, mode: .moviePlayback)
        LecteursNatifs.shared.fabrique = Fabrique()
        return true
    }

    func application(_ application: UIApplication, configurationForConnecting session: UISceneSession, options: UIScene.ConnectionOptions) -> UISceneConfiguration {
        let c = UISceneConfiguration(name: nil, sessionRole: session.role)
        c.delegateClass = Scene.self
        return c
    }
}

final class Scene: UIResponder, UIWindowSceneDelegate {
    var window: UIWindow?

    func scene(_ scene: UIScene, willConnectTo session: UISceneSession, options: UIScene.ConnectionOptions) {
        guard let scene = scene as? UIWindowScene else { return }
        let w = UIWindow(windowScene: scene)
        w.overrideUserInterfaceStyle = .dark
        w.backgroundColor = Racine.fond
        w.rootViewController = Racine()
        w.makeKeyAndVisible()
        window = w
    }
}

/// L'écran de l'appli, et ce que la lecture demande à la fenêtre : barres cachées, téléphone en paysage.
final class Racine: UIViewController {
    static let fond = UIColor(red: 0x08 / 255, green: 0x0A / 255, blue: 0x0F / 255, alpha: 1)

    private let ecran = PrincipalKt.lunarControleur()
    private var immersif: Bool { Fenetre.shared.immersif }
    private var telephone: Bool { traitCollection.userInterfaceIdiom == .phone }

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = Racine.fond
        addChild(ecran)
        ecran.view.frame = view.bounds
        ecran.view.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        view.addSubview(ecran.view)
        ecran.didMove(toParent: self)
        Fenetre.shared.surChangement = { [weak self] in self?.actualiser() }
    }

    override var prefersStatusBarHidden: Bool { immersif }
    override var prefersHomeIndicatorAutoHidden: Bool { immersif }
    override var preferredStatusBarStyle: UIStatusBarStyle { .lightContent }
    override var preferredStatusBarUpdateAnimation: UIStatusBarAnimation { .fade }

    /// Téléphone : debout dans l'appli, couché pendant une vidéo (comme sur Android). iPad : tous les sens.
    override var supportedInterfaceOrientations: UIInterfaceOrientationMask {
        guard telephone else { return .all }
        return immersif ? .landscape : .portrait
    }

    private func actualiser() {
        setNeedsStatusBarAppearanceUpdate()
        setNeedsUpdateOfHomeIndicatorAutoHidden()
        setNeedsUpdateOfSupportedInterfaceOrientations()
        guard telephone, let scene = view.window?.windowScene else { return }
        scene.requestGeometryUpdate(.iOS(interfaceOrientations: supportedInterfaceOrientations)) { e in
            NSLog("Lunar TV : rotation refusée, %@", e.localizedDescription)
        }
    }
}

/// Crée les lecteurs vidéo demandés par l'appli.
final class Fabrique: FabriqueNative {
    func apple(reglages: ReglagesNatifs, ecoute: EcouteNative) -> LecteurNatif { LecteurApple(reglages, ecoute) }
    func vlc(reglages: ReglagesNatifs, ecoute: EcouteNative) -> LecteurNatif { LecteurVLC(reglages, ecoute) }
}
