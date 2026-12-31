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

trait QueryKeyServiceGen[F[_, _, _, _, _]] {
  self =>

  /** HTTP GET /query-key */
  def checkQueryKey(): F[Unit, Nothing, Identity, Nothing, Nothing]

}

object QueryKeyServiceGen extends Service.Mixin[QueryKeyServiceGen, QueryKeyServiceOperation] {

  val id: ShapeId = ShapeId("smithy4s.example.guarded", "QueryKeyService")
  val version: String = "1.0.0"

  val hints: Hints = Hints(
    Hints.dynamic(ShapeId("alloy", "simpleRestJson"), smithy4s.Document.obj()),
    Hints.dynamic(ShapeId("smithy.api", "httpApiKeyAuth"), smithy4s.Document.obj("name" -> smithy4s.Document.fromString("api_key"), "in" -> smithy4s.Document.fromString("query"))),
  )

  def apply[F[_]](implicit F: Impl[F]): F.type = F

  object ErrorAware {
    def apply[F[_, _]](implicit F: ErrorAware[F]): F.type = F
    type Default[F[+_, +_]] = Constant[smithy4s.kinds.stubs.Kind2[F]#toKind5]
  }

  val endpoints: Vector[smithy4s.Endpoint[QueryKeyServiceOperation, ?, ?, ?, ?, ?]] = Vector(
    QueryKeyServiceOperation.CheckQueryKey,
  )

  def input[I, E, O, SI, SO](op: QueryKeyServiceOperation[I, E, O, SI, SO]): I = op.input
  def ordinal[I, E, O, SI, SO](op: QueryKeyServiceOperation[I, E, O, SI, SO]): Int = op.ordinal
  override def endpoint[I, E, O, SI, SO](op: QueryKeyServiceOperation[I, E, O, SI, SO]) = op.endpoint
  class Constant[P[-_, +_, +_, +_, +_]](value: P[Any, Nothing, Nothing, Nothing, Nothing]) extends QueryKeyServiceOperation.Transformed[QueryKeyServiceOperation, P](reified, const5(value))
  type Default[F[+_]] = Constant[smithy4s.kinds.stubs.Kind1[F]#toKind5]
  def reified: QueryKeyServiceGen[QueryKeyServiceOperation] = QueryKeyServiceOperation.reified
  def mapK5[P[_, _, _, _, _], P1[_, _, _, _, _]](alg: QueryKeyServiceGen[P], f: PolyFunction5[P, P1]): QueryKeyServiceGen[P1] = new QueryKeyServiceOperation.Transformed(alg, f)
  def fromPolyFunction[P[_, _, _, _, _]](f: PolyFunction5[QueryKeyServiceOperation, P]): QueryKeyServiceGen[P] = new QueryKeyServiceOperation.Transformed(reified, f)
  def toPolyFunction[P[_, _, _, _, _]](impl: QueryKeyServiceGen[P]): PolyFunction5[QueryKeyServiceOperation, P] = QueryKeyServiceOperation.toPolyFunction(impl)


  implicit final class TransformFunctorOps[F[_]](private val alg: FunctorAlgebra[QueryKeyServiceGen, F]) extends AnyVal {
    def transform: Transformation.PartiallyApplied[FunctorAlgebra[QueryKeyServiceGen, F]] = Transformation.of(alg)
  }

  implicit final class TransformBifunctorOps[F[_, _]](private val alg: BiFunctorAlgebra[QueryKeyServiceGen, F]) extends AnyVal {
    def transform: Transformation.PartiallyApplied[BiFunctorAlgebra[QueryKeyServiceGen, F]] = Transformation.of(alg)
  }

  implicit final class TransformOps[F[_, _, _, _, _]](private val alg: QueryKeyServiceGen[F]) extends AnyVal {
    def transform: Transformation.PartiallyApplied[QueryKeyServiceGen[F]] = Transformation.of(alg)
  }
}

sealed trait QueryKeyServiceOperation[Input, Err, Output, StreamedInput, StreamedOutput] {
  def run[F[_, _, _, _, _]](impl: QueryKeyServiceGen[F]): F[Input, Err, Output, StreamedInput, StreamedOutput]
  def ordinal: Int
  def input: Input
  def endpoint: Endpoint[QueryKeyServiceOperation, Input, Err, Output, StreamedInput, StreamedOutput]
}

object QueryKeyServiceOperation {

  object reified extends QueryKeyServiceGen[QueryKeyServiceOperation] {
    def checkQueryKey(): CheckQueryKey = CheckQueryKey()
  }
  class Transformed[P[_, _, _, _, _], P1[_ ,_ ,_ ,_ ,_]](alg: QueryKeyServiceGen[P], f: PolyFunction5[P, P1]) extends QueryKeyServiceGen[P1] {
    def checkQueryKey(): P1[Unit, Nothing, Identity, Nothing, Nothing] = f[Unit, Nothing, Identity, Nothing, Nothing](this.alg.checkQueryKey())
  }

  def toPolyFunction[P[_, _, _, _, _]](impl: QueryKeyServiceGen[P]): PolyFunction5[QueryKeyServiceOperation, P] = new PolyFunction5[QueryKeyServiceOperation, P] {
    def apply[I, E, O, SI, SO](op: QueryKeyServiceOperation[I, E, O, SI, SO]): P[I, E, O, SI, SO] = op.run(impl) 
  }
  final case class CheckQueryKey() extends QueryKeyServiceOperation[Unit, Nothing, Identity, Nothing, Nothing] {
    def run[F[_, _, _, _, _]](impl: QueryKeyServiceGen[F]): F[Unit, Nothing, Identity, Nothing, Nothing] = impl.checkQueryKey()
    def ordinal: Int = 0
    def input: Unit = ()
    def endpoint: smithy4s.Endpoint[QueryKeyServiceOperation,Unit, Nothing, Identity, Nothing, Nothing] = CheckQueryKey
  }
  object CheckQueryKey extends smithy4s.Endpoint[QueryKeyServiceOperation,Unit, Nothing, Identity, Nothing, Nothing] {
    val schema: OperationSchema[Unit, Nothing, Identity, Nothing, Nothing] = Schema.operation(ShapeId("smithy4s.example.guarded", "CheckQueryKey"))
      .withInput(unit)
      .withOutput(Identity.schema)
      .withHints(Hints.dynamic(ShapeId("smithy.api", "http"), smithy4s.Document.obj("method" -> smithy4s.Document.fromString("GET"), "uri" -> smithy4s.Document.fromString("/query-key"), "code" -> smithy4s.Document.fromLong(200L))), Hints.dynamic(ShapeId("smithy.api", "readonly"), smithy4s.Document.obj()))
    def wrap(input: Unit): CheckQueryKey = CheckQueryKey()
  }
}

