package smithy4s.example

import smithy4s.Hints
import smithy4s.Schema
import smithy4s.ShapeId
import smithy4s.ShapeTag
import smithy4s.schema.Schema.string
import smithy4s.schema.Schema.struct

final case class GetBookInput(id: String)

object GetBookInput extends ShapeTag.Companion[GetBookInput] {
  val id: ShapeId = ShapeId("smithy4s.example", "GetBookInput")

  val hints: Hints = Hints.empty

  // constructor using the original order from the spec
  private def make(id: String): GetBookInput = GetBookInput(id)

  implicit val schema: Schema[GetBookInput] = struct[GetBookInput](
    string.required[GetBookInput]("id", _.id).addHints(Hints.dynamic(ShapeId("smithy.api", "httpLabel"), smithy4s.Document.obj())),
  )(make).withId(id).addHints(hints)
}
