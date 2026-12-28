import AuthenticationServices
import ComposeApp
import CryptoKit
import UIKit

final class SystemSignInBrowser: NSObject, IosSignInBrowser, ASWebAuthenticationPresentationContextProviding {
    weak var controller: UIViewController?
    private var session: ASWebAuthenticationSession?

    func proof() -> IosBrowserProof {
        var random = SystemRandomNumberGenerator()
        let verifier = base64URL((0..<32).map { _ in UInt8.random(in: .min ... .max, using: &random) })
        let state = base64URL((0..<32).map { _ in UInt8.random(in: .min ... .max, using: &random) })
        let challenge = base64URL(SHA256.hash(data: Data(verifier.utf8)))
        return IosBrowserProof(verifier: verifier, challenge: challenge, state: state)
    }

    func open(url: String, callback: IosBrowserCallback) {
        guard let address = URL(string: url), controller?.viewIfLoaded?.window != nil else {
            callback.complete(uri: nil)
            return
        }
        let browser = ASWebAuthenticationSession(url: address, callbackURLScheme: "org.cenanaec.app") {
            [weak self] address, _ in
            DispatchQueue.main.async {
                self?.session = nil
                callback.complete(uri: address?.absoluteString)
            }
        }
        browser.presentationContextProvider = self
        session = browser
        if !browser.start() {
            session = nil
            callback.complete(uri: nil)
        }
    }

    func cancel() {
        session?.cancel()
        session = nil
    }

    func presentationAnchor(for session: ASWebAuthenticationSession) -> ASPresentationAnchor {
        controller?.viewIfLoaded?.window ?? ASPresentationAnchor()
    }

    private func base64URL<Bytes: Sequence>(_ bytes: Bytes) -> String where Bytes.Element == UInt8 {
        Data(bytes).base64EncodedString()
            .replacingOccurrences(of: "+", with: "-")
            .replacingOccurrences(of: "/", with: "_")
            .replacingOccurrences(of: "=", with: "")
    }
}
