package smithy4s.example

import smithy4s.Hints
import smithy4s.Schema
import smithy4s.ShapeId
import smithy4s.ShapeTag
import smithy4s.schema.Schema.string
import smithy4s.schema.Schema.struct

final case class Book(title: String)

object Book extends ShapeTag.Companion[Book] {
  val id: ShapeId = ShapeId("smithy4s.example", "Book")

  val hints: Hints = Hints.empty

  // constructor using the original order from the spec
  private def make(title: String): Book = Book(title)

  implicit val schema: Schema[Book] = struct[Book](
    string.required[Book]("title", _.title),
  )(make).withId(id).addHints(hints)
}
