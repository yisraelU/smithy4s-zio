package smithy4s.example.guarded

import smithy4s.Hints
import smithy4s.Schema
import smithy4s.ShapeId
import smithy4s.ShapeTag
import smithy4s.schema.Schema.string
import smithy4s.schema.Schema.struct

final case class PutThingInput(id: String)

object PutThingInput extends ShapeTag.Companion[PutThingInput] {
  val id: ShapeId = ShapeId("smithy4s.example.guarded", "PutThingInput")

  val hints: Hints = Hints(
    Hints.dynamic(ShapeId("smithy.api", "input"), smithy4s.Document.obj()),
  )

  // constructor using the original order from the spec
  private def make(id: String): PutThingInput = PutThingInput(id)

  implicit val schema: Schema[PutThingInput] = struct[PutThingInput](
    string.required[PutThingInput]("id", _.id).addHints(Hints.dynamic(ShapeId("smithy.api", "httpLabel"), smithy4s.Document.obj())),
  )(make).withId(id).addHints(hints)
}
