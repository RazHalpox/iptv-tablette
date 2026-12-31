// Ouvre sans arrêt de nouvelles connexions sécurisées avec les fonctions d'Apple, celles dont se sert Lunar TV sur iPhone et iPad.
// Sert à savoir si une connexion ratée pendant un essai vient de l'appli ou de la machine. Utilisation : reseau NOM SECONDES
import Foundation

let nom = CommandLine.arguments[1], duree = Double(CommandLine.arguments[2])!
let adresses = ["https://image.tmdb.org/", "https://api.themoviedb.org/3/configuration", "https://api.github.com/rate_limit"]

final class Suivi: NSObject, URLSessionDataDelegate, @unchecked Sendable {
    let verrou = NSLock(), depart = Date()
    var mesures = "", bonnes: [Int] = [], ratees = 0
    let groupe = DispatchGroup()
    func ms(_ a: Date?, _ b: Date?) -> String { a == nil || b == nil ? "-" : String(Int(b!.timeIntervalSince(a!) * 1000)) }

    func urlSession(_ s: URLSession, task: URLSessionTask, didFinishCollecting m: URLSessionTaskMetrics) {
        let t = m.transactionMetrics.map { "dns \(ms($0.domainLookupStartDate, $0.domainLookupEndDate)) tcp \(ms($0.connectStartDate, $0.secureConnectionStartDate)) tls \(ms($0.secureConnectionStartDate, $0.secureConnectionEndDate)) port \($0.localPort ?? 0) vers \($0.remoteAddress ?? "?")" }
        verrou.withLock { task.taskDescription = (task.taskDescription ?? "") + " " + t.joined(separator: " | ") + " total \(Int(m.taskInterval.duration * 1000))" }
    }

    func urlSession(_ s: URLSession, task: URLSessionTask, didCompleteWithError e: Error?) {
        verrou.withLock {
            let total = Int((task.taskDescription ?? "").components(separatedBy: "total ").last ?? "") ?? -1
            if let e = e as NSError? {
                ratees += 1
                print("@@\(nom) RATÉE à \(Int(Date().timeIntervalSince(depart))) s : \(task.originalRequest!.url!.host!) \(e.code) (\(e.userInfo["_kCFStreamErrorCodeKey"] ?? "")) \(task.taskDescription ?? "")")
            } else {
                bonnes.append(total)
                if total > 3000 { print("@@\(nom) lente à \(Int(Date().timeIntervalSince(depart))) s : \(task.originalRequest!.url!.host!) \(task.taskDescription ?? "")") }
            }
            fflush(stdout)
        }
        s.finishTasksAndInvalidate()
        groupe.leave()
    }
}

let suivi = Suivi()
while Date().timeIntervalSince(suivi.depart) < duree {
    for a in adresses {
        let c = URLSessionConfiguration.ephemeral
        c.urlCache = nil
        suivi.groupe.enter()
        var r = URLRequest(url: URL(string: a)!)
        r.timeoutInterval = 60
        URLSession(configuration: c, delegate: suivi, delegateQueue: nil).dataTask(with: r).resume()
    }
    Thread.sleep(forTimeInterval: 3)
}
_ = suivi.groupe.wait(timeout: .now() + 65)
let l = suivi.bonnes.sorted()
print("@@\(nom) : \(l.count) connexions bonnes, \(suivi.ratees) ratées, durée habituelle \(l.isEmpty ? 0 : l[l.count / 2]) ms, la plus longue \(l.last ?? 0) ms")
