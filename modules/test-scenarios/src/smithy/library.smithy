namespace smithy4s.example

use alloy#simpleRestJson

@simpleRestJson
service LibraryService {
  version: "0.0.1",
  operations: [GetBook, WhoAmI],
}

@readonly
@http(method: "GET", uri: "/books/{id}")
operation GetBook {
  input: GetBookInput,
  output: Book,
  errors: [BookNotFound, BookCheckedOut]
}

structure GetBookInput {
  @required
  @httpLabel
  id: String
}

structure Book {
  @required
  title: String
}

@error("client")
@httpError(404)
structure BookNotFound {
  @required
  id: String
}

@error("client")
@httpError(409)
structure BookCheckedOut {
  @required
  id: String
}

@readonly
@http(method: "GET", uri: "/whoami")
operation WhoAmI {
  output: WhoAmIOutput
}

structure WhoAmIOutput {
  @required
  name: String
}
