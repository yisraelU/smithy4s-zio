package smithy4s.example.guarded

import smithy4s.Hints
import smithy4s.Schema
import smithy4s.ShapeId
import smithy4s.ShapeTag
import smithy4s.schema.Schema.string
import smithy4s.schema.Schema.struct

final case class Identity(name: String)

object Identity extends ShapeTag.Companion[Identity] {
  val id: ShapeId = ShapeId("smithy4s.example.guarded", "Identity")

  val hints: Hints = Hints.empty

  // constructor using the original order from the spec
  private def make(name: String): Identity = Identity(name)

  implicit val schema: Schema[Identity] = struct[Identity](
    string.required[Identity]("name", _.name),
  )(make).withId(id).addHints(hints)
}
