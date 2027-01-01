$version: "2"

namespace smithy4s.example.guarded

use alloy#simpleRestJson

@simpleRestJson
@httpBearerAuth
@httpBasicAuth
@httpApiKeyAuth(name: "X-Api-Key", in: "header")
@auth([httpBearerAuth])
service GuardedService {
    version: "1.0.0"
    operations: [WhoAmI, Ping, Peek, WithKey, WithBasic, PutThing, CreateThing, Slow]
    errors: [Denied]
}

@readonly
@http(method: "GET", uri: "/whoami", code: 200)
operation WhoAmI {
    output: Identity
}

@readonly
@http(method: "GET", uri: "/ping", code: 200)
@auth([])
operation Ping {
    output: Identity
}

@readonly
@http(method: "GET", uri: "/peek", code: 200)
@optionalAuth
operation Peek {
    output: Identity
}

@readonly
@http(method: "GET", uri: "/key", code: 200)
@auth([httpApiKeyAuth])
operation WithKey {
    output: Identity
}

@readonly
@http(method: "GET", uri: "/basic", code: 200)
@auth([httpBasicAuth])
operation WithBasic {
    output: Identity
}

@idempotent
@http(method: "PUT", uri: "/thing/{id}", code: 200)
@auth([])
operation PutThing {
    input := {
        @httpLabel
        @required
        id: String
    }
    output: Attempts
}

@http(method: "POST", uri: "/thing", code: 200)
@auth([])
operation CreateThing {
    output: Attempts
}

@readonly
@http(method: "GET", uri: "/slow", code: 200)
@auth([])
operation Slow {
    output: Identity
}

structure Identity {
    @required
    name: String
}

structure Attempts {
    @required
    attempts: Integer
}

@error("client")
@httpError(401)
structure Denied {
    @required
    message: String
}

@simpleRestJson
@httpApiKeyAuth(name: "api_key", in: "query")
service QueryKeyService {
    version: "1.0.0"
    operations: [CheckQueryKey]
}

@readonly
@http(method: "GET", uri: "/query-key", code: 200)
operation CheckQueryKey {
    output: Identity
}

@simpleRestJson
@httpApiKeyAuth(name: "Authorization", in: "header", scheme: "ApiKey")
service SchemeKeyService {
    version: "1.0.0"
    operations: [CheckSchemeKey]
}

@readonly
@http(method: "GET", uri: "/scheme-key", code: 200)
operation CheckSchemeKey {
    output: Identity
}
