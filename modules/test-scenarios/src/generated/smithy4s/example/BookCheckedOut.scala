package smithy4s.example

import smithy4s.Hints
import smithy4s.Schema
import smithy4s.ShapeId
import smithy4s.ShapeTag
import smithy4s.Smithy4sThrowable
import smithy4s.schema.Schema.string
import smithy4s.schema.Schema.struct

final case class BookCheckedOut(id: String) extends Smithy4sThrowable

object BookCheckedOut extends ShapeTag.Companion[BookCheckedOut] {
  val id: ShapeId = ShapeId("smithy4s.example", "BookCheckedOut")

  val hints: Hints = Hints(
    Hints.dynamic(ShapeId("smithy.api", "error"), smithy4s.Document.fromString("client")),
    Hints.dynamic(ShapeId("smithy.api", "httpError"), smithy4s.Document.fromLong(409L)),
  )

  // constructor using the original order from the spec
  private def make(id: String): BookCheckedOut = BookCheckedOut(id)

  implicit val schema: Schema[BookCheckedOut] = struct[BookCheckedOut](
    string.required[BookCheckedOut]("id", _.id),
  )(make).withId(id).addHints(hints)
}
