import Foundation
import Testing
import NomdProtocol
@testable import NomdClient

@Suite struct NomdClientTests {
    let server = URL(string: "http://nomd.test:8080/")!
    let tokens = #"{"access_token":"a1","token_type":"Bearer","expires_in":3600,"refresh_token":"r1"}"#

    @Test func aPasswordLoginKeepsTheTokensAndCallsCarryThem() async throws {
        let fake = FakeServer()
        let store = MemoryCredentialStore()
        fake.on("POST", "/oauth/token", 200, tokens)
        fake.on("GET", "/api/v1/foods/search", 200, #"[{"id":"f1","name":"Apple","kind":"food","own":false,"perUnit":false,"portions":[],"hasPhoto":false}]"#)
        let client = NomdClient(server: server, store: store, transport: fake)
        try await client.logIn(username: "anna", password: "secret word")
        #expect(store.load().accessToken == "a1")
        #expect(store.load().refreshToken == "r1")
        let form = fake.form(fake.requests[0])
        #expect(form["grant_type"] == "password")
        #expect(form["username"] == "anna")
        #expect(form["password"] == "secret word")
        let found = try await client.search("green apple", limit: 5)
        #expect(found.first?.name == "Apple")
        #expect(fake.requests[1].value(forHTTPHeaderField: "Authorization") == "Bearer a1")
        #expect(fake.requests[1].url?.query == "limit=5&q=green%20apple")
    }

    @Test func aWrongPasswordIsTheServersWords() async throws {
        let fake = FakeServer()
        fake.on("POST", "/oauth/token", 400, #"{"error":"invalid_grant","error_description":"Wrong login or password"}"#)
        let client = NomdClient(server: server, store: MemoryCredentialStore(), transport: fake)
        await #expect(throws: ServerError(status: 400, code: "invalid_grant", message: "Wrong login or password")) {
            try await client.logIn(username: "anna", password: "no")
        }
    }

    @Test func aPairingOfferLogsInWithoutWaiting() async throws {
        let fake = FakeServer()
        let store = MemoryCredentialStore()
        fake.on("POST", "/oauth/device_authorization", 200,
                #"{"device_code":"d1","user_code":"AB-CD","verification_uri":"v","verification_uri_complete":"v","expires_in":600,"interval":5}"#)
        fake.on("POST", "/oauth/token", 200, tokens)
        let client = NomdClient(server: server, store: store, transport: fake)
        let link = try #require(PairingLink("nomd://pair?server=http%3A%2F%2Fnomd.test%3A8080&offer=xyz"))
        #expect(link.server == URL(string: "http://nomd.test:8080"))
        try await client.pair(offer: link.offer)
        #expect(fake.form(fake.requests[0])["pairing_offer"] == "xyz")
        #expect(fake.form(fake.requests[1])["device_code"] == "d1")
        #expect(store.load().accessToken == "a1")
    }

    @Test func pairingLinksOfOtherAppsAreNotOnes() {
        #expect(PairingLink("joi://pair?server=x&offer=y") == nil)
        #expect(PairingLink("nomd://pair?server=x") == nil)
        #expect(PairingLink("nomd://pair?server=-&offer=y")?.server == nil)
        #expect(PairingLink("nomd://pair?server=192.168.1.5:8080&offer=y")?.server == URL(string: "http://192.168.1.5:8080"))
    }

    @Test func anEndedTokenIsRefreshedOnceAndTheCallMadeAgain() async throws {
        let fake = FakeServer()
        let store = MemoryCredentialStore(Credentials(accessToken: "old", refreshToken: "r0", accessExpires: Date().addingTimeInterval(3600)))
        fake.on("GET", "/api/v1/profile", 401, #"{"error":"no"}"#)
        fake.on("GET", "/api/v1/profile", 200, #"{"computeTdee":true,"exerciseNotBudgeted":false,"automaticCalories":false,"targetUnreachable":false,"automaticPossible":true,"exerciseAdds":true,"equations":[]}"#)
        fake.on("POST", "/oauth/token", 200, tokens)
        let client = NomdClient(server: server, store: store, transport: fake)
        let profile = try await client.profile()
        #expect(profile.computeTdee)
        #expect(fake.requests.map { $0.url!.path } == ["/api/v1/profile", "/oauth/token", "/api/v1/profile"])
        #expect(fake.requests[2].value(forHTTPHeaderField: "Authorization") == "Bearer a1")
    }

    @Test func anErrorOfTheApiCarriesItsMessageAndAMissingPhotoIsNil() async throws {
        let fake = FakeServer()
        fake.on("POST", "/api/v1/assistant/log", 409, #"{"error":"No language model is set up"}"#)
        let client = NomdClient(server: server, store: MemoryCredentialStore(Credentials(token: "k")), transport: fake)
        await #expect(throws: ServerError(status: 409, code: "http_409", message: "No language model is set up")) {
            try await client.assistantLog(LogRequest(day: "2026-12-04", messages: [ChatMessage(role: "user", text: "an apple")]))
        }
        #expect(try await client.foodPhoto("f1") == nil)
        #expect(fake.requests[0].timeoutInterval == NomdClient.assistantTimeout)
        let body = try JSONSerialization.jsonObject(with: fake.requests[0].httpBody!) as? [String: Any]
        #expect(body?["day"] as? String == "2026-12-04")
    }

    @Test func aTurnWhoseConnectionWasLostIsSentAgainWithItsKey() async throws {
        let fake = FakeServer()
        fake.on("POST", "/api/v1/assistant/chat", 200, #"{"text":"Fine."}"#)
        let client = NomdClient(server: server, store: MemoryCredentialStore(Credentials(token: "k")), transport: fake)
        await client.setTurnRetryDelay(.milliseconds(1))
        // the app went to the background: the connection was lost, twice
        fake.drop(.networkConnectionLost, .notConnectedToInternet)
        let answer = try await client.assistantChat(ChatRequest(day: "2026-12-04", messages: [ChatMessage(role: "user", text: "ok?")]))
        #expect(answer.text == "Fine.")
        let turns = fake.requests.map { URLComponents(url: $0.url!, resolvingAgainstBaseURL: false)!.queryItems?.first { $0.name == "turn" }?.value }
        #expect(turns.count == 3)
        #expect(turns[0] != nil && turns.allSatisfy { $0 == turns[0] })
        #expect(fake.requests.allSatisfy { $0.httpBody == fake.requests[0].httpBody })

        // a turn that ran out of time is not sent again, and a new turn has a new key
        fake.drop(.timedOut)
        await #expect(throws: URLError.self) {
            _ = try await client.assistantChat(ChatRequest(day: "2026-12-04", messages: [ChatMessage(role: "user", text: "ok?")]))
        }
        #expect(fake.requests.count == 4)
        let last = URLComponents(url: fake.requests[3].url!, resolvingAgainstBaseURL: false)!.queryItems?.first { $0.name == "turn" }?.value
        #expect(last != nil && last != turns[0])
    }

    @Test func anOfferIsLookedAtAndAccepted() async throws {
        let fake = FakeServer()
        let share = #"{"id":"s1","kind":"recipe","status":"pending","name":"Soup","person":{"login":"anna","name":"Anna"},"update":false}"#
        fake.on("GET", "/api/v1/shares", 200, #"{"received":[\#(share)],"sent":[],"people":[{"login":"anna","name":"Anna"}]}"#)
        fake.on("GET", "/api/v1/shares/s1", 200, #"{"share":\#(share),"perUnit":false,"nutrients":[],"parts":[{"name":"Leek","amount":200,"perUnit":false,"copied":true}],"copied":1}"#)
        fake.on("POST", "/api/v1/shares/s1/accept", 200, #"{"food":"f9"}"#)
        let store = MemoryCredentialStore()
        let client = NomdClient(server: server, store: store, transport: fake)
        await client.useKey("k")
        let shares = try await client.shares()
        #expect(shares.received.first?.person.name == "Anna")
        let look = try await client.lookAtShare("s1")
        #expect(look.parts.first?.copied == true)
        #expect(look.mine == nil)
        #expect(try await client.acceptShare("s1", ShareAccept(update: true)).food == "f9")
        #expect(fake.requests.last?.httpMethod == "POST")
    }
}
