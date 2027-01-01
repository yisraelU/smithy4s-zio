$version: "2"

namespace example.orders

use alloy#simpleRestJson

@simpleRestJson
@httpBearerAuth
service OrderService {
    version: "1.0.0"
    operations: [GetOrder, PlaceOrder, CancelOrder, Health]
    errors: [NotSignedIn, Overloaded]
}

@readonly
@http(method: "GET", uri: "/orders/{id}", code: 200)
operation GetOrder {
    input := {
        @httpLabel
        @required
        id: String
    }
    output: Order
    errors: [OrderNotFound]
}

@http(method: "POST", uri: "/orders", code: 201)
operation PlaceOrder {
    input := {
        @required
        item: String

        @required
        quantity: Integer
    }
    output: Order
}

@idempotent
@http(method: "DELETE", uri: "/orders/{id}", code: 204)
operation CancelOrder {
    input := {
        @httpLabel
        @required
        id: String
    }
    errors: [OrderNotFound]
}

@readonly
@auth([])
@http(method: "GET", uri: "/health", code: 200)
operation Health {
    output := {
        @required
        status: String
    }
}

structure Order {
    @required
    id: String

    @required
    item: String

    @required
    quantity: Integer

    @required
    placedBy: String
}

@error("client")
@httpError(404)
structure OrderNotFound {
    @required
    id: String
}

@error("client")
@httpError(401)
structure NotSignedIn {
    @required
    message: String
}

@error("server")
@httpError(503)
structure Overloaded {
    @required
    message: String
}
