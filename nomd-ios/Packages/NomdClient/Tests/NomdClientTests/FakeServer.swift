import Foundation
@testable import NomdClient

/// A server in memory: answers by method and path (the query left out), records what it was asked.
final class FakeServer: HTTPTransport, @unchecked Sendable {
    struct Answer {
        var status: Int
        var body: String
    }

    private let lock = NSLock()
    private var answers: [String: [Answer]] = [:]
    private(set) var requests: [URLRequest] = []
    private var downWith: URLError.Code?
    private var drops: [URLError.Code] = []

    /// The next calls reach the server, but their connection is lost before the answer (one call per code).
    func drop(_ codes: URLError.Code...) {
        lock.withLock { drops += codes }
    }

    /// The server can't be reached (`.notConnectedToInternet`, `.timedOut`...); nil: it answers again.
    func down(_ code: URLError.Code?) {
        lock.withLock { downWith = code }
    }

    /// The answers of `method path`, one per call (the last one repeats).
    func on(_ method: String, _ path: String, _ status: Int = 200, _ body: String) {
        lock.withLock { answers[method + " " + path, default: []].append(Answer(status: status, body: body)) }
    }

    func send(_ request: URLRequest) async throws -> (Data, HTTPURLResponse) {
        if let code = lock.withLock({ downWith }) { throw URLError(code) }
        let key = (request.httpMethod ?? "GET") + " " + (request.url?.path ?? "")
        let dropped: URLError.Code? = lock.withLock {
            guard !drops.isEmpty else { return nil }
            requests.append(request)
            return drops.removeFirst()
        }
        if let dropped { throw URLError(dropped) }
        let answer: Answer? = lock.withLock {
            requests.append(request)
            guard var list = answers[key], !list.isEmpty else { return nil }
            let first = list.count > 1 ? list.removeFirst() : list[0]
            answers[key] = list
            return first
        }
        let found = answer ?? Answer(status: 404, body: #"{"error":"Not found: \#(key)"}"#)
        let response = HTTPURLResponse(url: request.url!, statusCode: found.status, httpVersion: nil, headerFields: nil)!
        return (Data(found.body.utf8), response)
    }

    func form(_ request: URLRequest) -> [String: String] {
        let text = String(decoding: request.httpBody ?? Data(), as: UTF8.self)
        var form: [String: String] = [:]
        for pair in text.split(separator: "&") {
            let parts = pair.split(separator: "=", maxSplits: 1).map { String($0).removingPercentEncoding ?? String($0) }
            form[parts[0]] = parts.count > 1 ? parts[1] : ""
        }
        return form
    }
}
