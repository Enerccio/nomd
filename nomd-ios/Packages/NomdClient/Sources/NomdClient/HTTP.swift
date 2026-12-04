import Foundation

/// One HTTP call, so that tests have none of the network.
public protocol HTTPTransport: Sendable {
    func send(_ request: URLRequest) async throws -> (Data, HTTPURLResponse)
}

public struct URLSessionTransport: HTTPTransport {
    private let session: URLSession

    public init(session: URLSession = URLSession(configuration: .ephemeral)) {
        self.session = session
    }

    public func send(_ request: URLRequest) async throws -> (Data, HTTPURLResponse) {
        let (data, response) = try await session.data(for: request, delegate: RedirectKeeper(original: request))
        guard let http = response as? HTTPURLResponse else { throw URLError(.badServerResponse) }
        return (data, http)
    }
}

/// Follows a redirect with the same request: URLSession turns a POST into a GET without its body on a 301 or 302, so a
/// server address that redirects (`http://` to `https://` at a reverse proxy, a missing slash) broke the login with the
/// server's "Use POST". The credentials go along only to the same host.
final class RedirectKeeper: NSObject, URLSessionTaskDelegate, Sendable {
    private let original: URLRequest

    init(original: URLRequest) {
        self.original = original
    }

    func urlSession(_ session: URLSession, task: URLSessionTask, willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest) async -> URLRequest? {
        Self.follow(original, to: request)
    }

    /// The original request sent to the redirect's address.
    static func follow(_ original: URLRequest, to redirected: URLRequest) -> URLRequest {
        guard let url = redirected.url else { return redirected }
        var request = original
        request.url = url
        if url.host?.lowercased() != original.url?.host?.lowercased() {
            request.setValue(nil, forHTTPHeaderField: "Authorization")
        }
        return request
    }
}

/// The server answered with an error: `code` is OAuth's (`authorization_pending`, `invalid_grant`...), else `http_<status>`;
/// `message` is the server's words, for the user.
public struct ServerError: Error, Equatable, CustomStringConvertible, Sendable {
    public let status: Int
    public let code: String
    public let message: String

    public init(status: Int, code: String, message: String) {
        self.status = status
        self.code = code
        self.message = message
    }

    public var description: String { "\(status) \(code): \(message)" }
}
