package smithy4s.example.guarded

import smithy4s.Endpoint
import smithy4s.Hints
import smithy4s.Schema
import smithy4s.Service
import smithy4s.ShapeId
import smithy4s.Transformation
import smithy4s.kinds.BiFunctorAlgebra
import smithy4s.kinds.FunctorAlgebra
import smithy4s.kinds.PolyFunction5
import smithy4s.kinds.toPolyFunction5.const5
import smithy4s.schema.OperationSchema
import smithy4s.schema.Schema.unit

trait SchemeKeyServiceGen[F[_, _, _, _, _]] {
  self =>

  /** HTTP GET /scheme-key */
  def checkSchemeKey(): F[Unit, Nothing, Identity, Nothing, Nothing]

}

object SchemeKeyServiceGen extends Service.Mixin[SchemeKeyServiceGen, SchemeKeyServiceOperation] {

  val id: ShapeId = ShapeId("smithy4s.example.guarded", "SchemeKeyService")
  val version: String = "1.0.0"

  val hints: Hints = Hints(
    Hints.dynamic(ShapeId("alloy", "simpleRestJson"), smithy4s.Document.obj()),
    Hints.dynamic(ShapeId("smithy.api", "httpApiKeyAuth"), smithy4s.Document.obj("name" -> smithy4s.Document.fromString("Authorization"), "in" -> smithy4s.Document.fromString("header"), "scheme" -> smithy4s.Document.fromString("ApiKey"))),
  )

  def apply[F[_]](implicit F: Impl[F]): F.type = F

  object ErrorAware {
    def apply[F[_, _]](implicit F: ErrorAware[F]): F.type = F
    type Default[F[+_, +_]] = Constant[smithy4s.kinds.stubs.Kind2[F]#toKind5]
  }

  val endpoints: Vector[smithy4s.Endpoint[SchemeKeyServiceOperation, ?, ?, ?, ?, ?]] = Vector(
    SchemeKeyServiceOperation.CheckSchemeKey,
  )

  def input[I, E, O, SI, SO](op: SchemeKeyServiceOperation[I, E, O, SI, SO]): I = op.input
  def ordinal[I, E, O, SI, SO](op: SchemeKeyServiceOperation[I, E, O, SI, SO]): Int = op.ordinal
  override def endpoint[I, E, O, SI, SO](op: SchemeKeyServiceOperation[I, E, O, SI, SO]) = op.endpoint
  class Constant[P[-_, +_, +_, +_, +_]](value: P[Any, Nothing, Nothing, Nothing, Nothing]) extends SchemeKeyServiceOperation.Transformed[SchemeKeyServiceOperation, P](reified, const5(value))
  type Default[F[+_]] = Constant[smithy4s.kinds.stubs.Kind1[F]#toKind5]
  def reified: SchemeKeyServiceGen[SchemeKeyServiceOperation] = SchemeKeyServiceOperation.reified
  def mapK5[P[_, _, _, _, _], P1[_, _, _, _, _]](alg: SchemeKeyServiceGen[P], f: PolyFunction5[P, P1]): SchemeKeyServiceGen[P1] = new SchemeKeyServiceOperation.Transformed(alg, f)
  def fromPolyFunction[P[_, _, _, _, _]](f: PolyFunction5[SchemeKeyServiceOperation, P]): SchemeKeyServiceGen[P] = new SchemeKeyServiceOperation.Transformed(reified, f)
  def toPolyFunction[P[_, _, _, _, _]](impl: SchemeKeyServiceGen[P]): PolyFunction5[SchemeKeyServiceOperation, P] = SchemeKeyServiceOperation.toPolyFunction(impl)


  implicit final class TransformFunctorOps[F[_]](private val alg: FunctorAlgebra[SchemeKeyServiceGen, F]) extends AnyVal {
    def transform: Transformation.PartiallyApplied[FunctorAlgebra[SchemeKeyServiceGen, F]] = Transformation.of(alg)
  }

  implicit final class TransformBifunctorOps[F[_, _]](private val alg: BiFunctorAlgebra[SchemeKeyServiceGen, F]) extends AnyVal {
    def transform: Transformation.PartiallyApplied[BiFunctorAlgebra[SchemeKeyServiceGen, F]] = Transformation.of(alg)
  }

  implicit final class TransformOps[F[_, _, _, _, _]](private val alg: SchemeKeyServiceGen[F]) extends AnyVal {
    def transform: Transformation.PartiallyApplied[SchemeKeyServiceGen[F]] = Transformation.of(alg)
  }
}

sealed trait SchemeKeyServiceOperation[Input, Err, Output, StreamedInput, StreamedOutput] {
  def run[F[_, _, _, _, _]](impl: SchemeKeyServiceGen[F]): F[Input, Err, Output, StreamedInput, StreamedOutput]
  def ordinal: Int
  def input: Input
  def endpoint: Endpoint[SchemeKeyServiceOperation, Input, Err, Output, StreamedInput, StreamedOutput]
}

object SchemeKeyServiceOperation {

  object reified extends SchemeKeyServiceGen[SchemeKeyServiceOperation] {
    def checkSchemeKey(): CheckSchemeKey = CheckSchemeKey()
  }
  class Transformed[P[_, _, _, _, _], P1[_ ,_ ,_ ,_ ,_]](alg: SchemeKeyServiceGen[P], f: PolyFunction5[P, P1]) extends SchemeKeyServiceGen[P1] {
    def checkSchemeKey(): P1[Unit, Nothing, Identity, Nothing, Nothing] = f[Unit, Nothing, Identity, Nothing, Nothing](this.alg.checkSchemeKey())
  }

  def toPolyFunction[P[_, _, _, _, _]](impl: SchemeKeyServiceGen[P]): PolyFunction5[SchemeKeyServiceOperation, P] = new PolyFunction5[SchemeKeyServiceOperation, P] {
    def apply[I, E, O, SI, SO](op: SchemeKeyServiceOperation[I, E, O, SI, SO]): P[I, E, O, SI, SO] = op.run(impl) 
  }
  final case class CheckSchemeKey() extends SchemeKeyServiceOperation[Unit, Nothing, Identity, Nothing, Nothing] {
    def run[F[_, _, _, _, _]](impl: SchemeKeyServiceGen[F]): F[Unit, Nothing, Identity, Nothing, Nothing] = impl.checkSchemeKey()
    def ordinal: Int = 0
    def input: Unit = ()
    def endpoint: smithy4s.Endpoint[SchemeKeyServiceOperation,Unit, Nothing, Identity, Nothing, Nothing] = CheckSchemeKey
  }
  object CheckSchemeKey extends smithy4s.Endpoint[SchemeKeyServiceOperation,Unit, Nothing, Identity, Nothing, Nothing] {
    val schema: OperationSchema[Unit, Nothing, Identity, Nothing, Nothing] = Schema.operation(ShapeId("smithy4s.example.guarded", "CheckSchemeKey"))
      .withInput(unit)
      .withOutput(Identity.schema)
      .withHints(Hints.dynamic(ShapeId("smithy.api", "http"), smithy4s.Document.obj("method" -> smithy4s.Document.fromString("GET"), "uri" -> smithy4s.Document.fromString("/scheme-key"), "code" -> smithy4s.Document.fromLong(200L))), Hints.dynamic(ShapeId("smithy.api", "readonly"), smithy4s.Document.obj()))
    def wrap(input: Unit): CheckSchemeKey = CheckSchemeKey()
  }
}

