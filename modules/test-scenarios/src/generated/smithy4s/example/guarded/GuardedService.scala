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
import smithy4s.schema.ErrorSchema
import smithy4s.schema.OperationSchema
import smithy4s.schema.Schema.bijection
import smithy4s.schema.Schema.union
import smithy4s.schema.Schema.unit

trait GuardedServiceGen[F[_, _, _, _, _]] {
  self =>

  /** HTTP POST /thing */
  def createThing(): F[Unit, GuardedServiceOperation.CreateThingError, Attempts, Nothing, Nothing]
  /** HTTP GET /whoami */
  def whoAmI(): F[Unit, GuardedServiceOperation.WhoAmIError, Identity, Nothing, Nothing]
  /** HTTP GET /peek */
  def peek(): F[Unit, GuardedServiceOperation.PeekError, Identity, Nothing, Nothing]
  /** HTTP GET /ping */
  def ping(): F[Unit, GuardedServiceOperation.PingError, Identity, Nothing, Nothing]
  /** HTTP GET /slow */
  def slow(): F[Unit, GuardedServiceOperation.SlowError, Identity, Nothing, Nothing]
  /** HTTP GET /key */
  def withKey(): F[Unit, GuardedServiceOperation.WithKeyError, Identity, Nothing, Nothing]
  /** HTTP GET /basic */
  def withBasic(): F[Unit, GuardedServiceOperation.WithBasicError, Identity, Nothing, Nothing]
  /** HTTP PUT /thing/{id} */
  def putThing(id: String): F[PutThingInput, GuardedServiceOperation.PutThingError, Attempts, Nothing, Nothing]

}

object GuardedServiceGen extends Service.Mixin[GuardedServiceGen, GuardedServiceOperation] {

  val id: ShapeId = ShapeId("smithy4s.example.guarded", "GuardedService")
  val version: String = "1.0.0"

  val hints: Hints = Hints(
    Hints.dynamic(ShapeId("alloy", "simpleRestJson"), smithy4s.Document.obj()),
    Hints.dynamic(ShapeId("smithy.api", "auth"), smithy4s.Document.array(smithy4s.Document.fromString("smithy.api#httpBearerAuth"))),
    Hints.dynamic(ShapeId("smithy.api", "httpApiKeyAuth"), smithy4s.Document.obj("name" -> smithy4s.Document.fromString("X-Api-Key"), "in" -> smithy4s.Document.fromString("header"))),
    Hints.dynamic(ShapeId("smithy.api", "httpBasicAuth"), smithy4s.Document.obj()),
    Hints.dynamic(ShapeId("smithy.api", "httpBearerAuth"), smithy4s.Document.obj()),
  )

  def apply[F[_]](implicit F: Impl[F]): F.type = F

  object ErrorAware {
    def apply[F[_, _]](implicit F: ErrorAware[F]): F.type = F
    type Default[F[+_, +_]] = Constant[smithy4s.kinds.stubs.Kind2[F]#toKind5]
  }

  val endpoints: Vector[smithy4s.Endpoint[GuardedServiceOperation, ?, ?, ?, ?, ?]] = Vector(
    GuardedServiceOperation.CreateThing,
    GuardedServiceOperation.WhoAmI,
    GuardedServiceOperation.Peek,
    GuardedServiceOperation.Ping,
    GuardedServiceOperation.Slow,
    GuardedServiceOperation.WithKey,
    GuardedServiceOperation.WithBasic,
    GuardedServiceOperation.PutThing,
  )

  def input[I, E, O, SI, SO](op: GuardedServiceOperation[I, E, O, SI, SO]): I = op.input
  def ordinal[I, E, O, SI, SO](op: GuardedServiceOperation[I, E, O, SI, SO]): Int = op.ordinal
  override def endpoint[I, E, O, SI, SO](op: GuardedServiceOperation[I, E, O, SI, SO]) = op.endpoint
  class Constant[P[-_, +_, +_, +_, +_]](value: P[Any, Nothing, Nothing, Nothing, Nothing]) extends GuardedServiceOperation.Transformed[GuardedServiceOperation, P](reified, const5(value))
  type Default[F[+_]] = Constant[smithy4s.kinds.stubs.Kind1[F]#toKind5]
  def reified: GuardedServiceGen[GuardedServiceOperation] = GuardedServiceOperation.reified
  def mapK5[P[_, _, _, _, _], P1[_, _, _, _, _]](alg: GuardedServiceGen[P], f: PolyFunction5[P, P1]): GuardedServiceGen[P1] = new GuardedServiceOperation.Transformed(alg, f)
  def fromPolyFunction[P[_, _, _, _, _]](f: PolyFunction5[GuardedServiceOperation, P]): GuardedServiceGen[P] = new GuardedServiceOperation.Transformed(reified, f)
  def toPolyFunction[P[_, _, _, _, _]](impl: GuardedServiceGen[P]): PolyFunction5[GuardedServiceOperation, P] = GuardedServiceOperation.toPolyFunction(impl)

  type CreateThingError = GuardedServiceOperation.CreateThingError
  val CreateThingError = GuardedServiceOperation.CreateThingError
  type WhoAmIError = GuardedServiceOperation.WhoAmIError
  val WhoAmIError = GuardedServiceOperation.WhoAmIError
  type PeekError = GuardedServiceOperation.PeekError
  val PeekError = GuardedServiceOperation.PeekError
  type PingError = GuardedServiceOperation.PingError
  val PingError = GuardedServiceOperation.PingError
  type SlowError = GuardedServiceOperation.SlowError
  val SlowError = GuardedServiceOperation.SlowError
  type WithKeyError = GuardedServiceOperation.WithKeyError
  val WithKeyError = GuardedServiceOperation.WithKeyError
  type WithBasicError = GuardedServiceOperation.WithBasicError
  val WithBasicError = GuardedServiceOperation.WithBasicError
  type PutThingError = GuardedServiceOperation.PutThingError
  val PutThingError = GuardedServiceOperation.PutThingError

  implicit final class TransformFunctorOps[F[_]](private val alg: FunctorAlgebra[GuardedServiceGen, F]) extends AnyVal {
    def transform: Transformation.PartiallyApplied[FunctorAlgebra[GuardedServiceGen, F]] = Transformation.of(alg)
  }

  implicit final class TransformBifunctorOps[F[_, _]](private val alg: BiFunctorAlgebra[GuardedServiceGen, F]) extends AnyVal {
    def transform: Transformation.PartiallyApplied[BiFunctorAlgebra[GuardedServiceGen, F]] = Transformation.of(alg)
  }

  implicit final class TransformOps[F[_, _, _, _, _]](private val alg: GuardedServiceGen[F]) extends AnyVal {
    def transform: Transformation.PartiallyApplied[GuardedServiceGen[F]] = Transformation.of(alg)
  }
}

sealed trait GuardedServiceOperation[Input, Err, Output, StreamedInput, StreamedOutput] {
  def run[F[_, _, _, _, _]](impl: GuardedServiceGen[F]): F[Input, Err, Output, StreamedInput, StreamedOutput]
  def ordinal: Int
  def input: Input
  def endpoint: Endpoint[GuardedServiceOperation, Input, Err, Output, StreamedInput, StreamedOutput]
}

object GuardedServiceOperation {

  object reified extends GuardedServiceGen[GuardedServiceOperation] {
    def createThing(): CreateThing = CreateThing()
    def whoAmI(): WhoAmI = WhoAmI()
    def peek(): Peek = Peek()
    def ping(): Ping = Ping()
    def slow(): Slow = Slow()
    def withKey(): WithKey = WithKey()
    def withBasic(): WithBasic = WithBasic()
    def putThing(id: String): PutThing = PutThing(PutThingInput(id))
  }
  class Transformed[P[_, _, _, _, _], P1[_ ,_ ,_ ,_ ,_]](alg: GuardedServiceGen[P], f: PolyFunction5[P, P1]) extends GuardedServiceGen[P1] {
    def createThing(): P1[Unit, GuardedServiceOperation.CreateThingError, Attempts, Nothing, Nothing] = f[Unit, GuardedServiceOperation.CreateThingError, Attempts, Nothing, Nothing](this.alg.createThing())
    def whoAmI(): P1[Unit, GuardedServiceOperation.WhoAmIError, Identity, Nothing, Nothing] = f[Unit, GuardedServiceOperation.WhoAmIError, Identity, Nothing, Nothing](this.alg.whoAmI())
    def peek(): P1[Unit, GuardedServiceOperation.PeekError, Identity, Nothing, Nothing] = f[Unit, GuardedServiceOperation.PeekError, Identity, Nothing, Nothing](this.alg.peek())
    def ping(): P1[Unit, GuardedServiceOperation.PingError, Identity, Nothing, Nothing] = f[Unit, GuardedServiceOperation.PingError, Identity, Nothing, Nothing](this.alg.ping())
    def slow(): P1[Unit, GuardedServiceOperation.SlowError, Identity, Nothing, Nothing] = f[Unit, GuardedServiceOperation.SlowError, Identity, Nothing, Nothing](this.alg.slow())
    def withKey(): P1[Unit, GuardedServiceOperation.WithKeyError, Identity, Nothing, Nothing] = f[Unit, GuardedServiceOperation.WithKeyError, Identity, Nothing, Nothing](this.alg.withKey())
    def withBasic(): P1[Unit, GuardedServiceOperation.WithBasicError, Identity, Nothing, Nothing] = f[Unit, GuardedServiceOperation.WithBasicError, Identity, Nothing, Nothing](this.alg.withBasic())
    def putThing(id: String): P1[PutThingInput, GuardedServiceOperation.PutThingError, Attempts, Nothing, Nothing] = f[PutThingInput, GuardedServiceOperation.PutThingError, Attempts, Nothing, Nothing](this.alg.putThing(id))
  }

  def toPolyFunction[P[_, _, _, _, _]](impl: GuardedServiceGen[P]): PolyFunction5[GuardedServiceOperation, P] = new PolyFunction5[GuardedServiceOperation, P] {
    def apply[I, E, O, SI, SO](op: GuardedServiceOperation[I, E, O, SI, SO]): P[I, E, O, SI, SO] = op.run(impl) 
  }
  final case class CreateThing() extends GuardedServiceOperation[Unit, GuardedServiceOperation.CreateThingError, Attempts, Nothing, Nothing] {
    def run[F[_, _, _, _, _]](impl: GuardedServiceGen[F]): F[Unit, GuardedServiceOperation.CreateThingError, Attempts, Nothing, Nothing] = impl.createThing()
    def ordinal: Int = 0
    def input: Unit = ()
    def endpoint: smithy4s.Endpoint[GuardedServiceOperation,Unit, GuardedServiceOperation.CreateThingError, Attempts, Nothing, Nothing] = CreateThing
  }
  object CreateThing extends smithy4s.Endpoint[GuardedServiceOperation,Unit, GuardedServiceOperation.CreateThingError, Attempts, Nothing, Nothing] {
    val schema: OperationSchema[Unit, GuardedServiceOperation.CreateThingError, Attempts, Nothing, Nothing] = Schema.operation(ShapeId("smithy4s.example.guarded", "CreateThing"))
      .withInput(unit)
      .withError(CreateThingError.errorSchema)
      .withOutput(Attempts.schema)
      .withHints(Hints.dynamic(ShapeId("smithy.api", "auth"), smithy4s.Document.array()), Hints.dynamic(ShapeId("smithy.api", "http"), smithy4s.Document.obj("method" -> smithy4s.Document.fromString("POST"), "uri" -> smithy4s.Document.fromString("/thing"), "code" -> smithy4s.Document.fromLong(200L))))
    def wrap(input: Unit): CreateThing = CreateThing()
  }
  sealed trait CreateThingError extends scala.Product with scala.Serializable { self =>
    @inline final def widen: CreateThingError = this
    def $ordinal: Int

    object project {
      def denied: Option[Denied] = CreateThingError.DeniedCase.alt.project.lift(self).map(_.denied)
    }

    def accept[A](visitor: CreateThingError.Visitor[A]): A = this match {
      case value: CreateThingError.DeniedCase => visitor.denied(value.denied)
    }
  }
  object CreateThingError extends ErrorSchema.Companion[CreateThingError] {

    def denied(denied: Denied): CreateThingError = DeniedCase(denied)

    val id: ShapeId = ShapeId("smithy4s.example.guarded", "CreateThingError")

    val hints: Hints = Hints.empty

    final case class DeniedCase(denied: Denied) extends CreateThingError { final def $ordinal: Int = 0 }

    object DeniedCase {
      val hints: Hints = Hints.empty
      val schema: Schema[CreateThingError.DeniedCase] = bijection(Denied.schema.addHints(hints), CreateThingError.DeniedCase(_), _.denied)
      val alt = schema.oneOf[CreateThingError]("Denied")
    }

    trait Visitor[A] {
      def denied(value: Denied): A
    }

    object Visitor {
      trait Default[A] extends Visitor[A] {
        def default: A
        def denied(value: Denied): A = default
      }
    }

    implicit val schema: Schema[CreateThingError] = union[CreateThingError](
      CreateThingError.DeniedCase.alt,
    ){
      _.$ordinal
    }
    def liftError(throwable: Throwable): Option[CreateThingError] = throwable match {
      case e: Denied => Some(CreateThingError.DeniedCase(e))
      case _ => None
    }
    def unliftError(e: CreateThingError): Throwable = e match {
      case CreateThingError.DeniedCase(e) => e
    }
  }
  final case class WhoAmI() extends GuardedServiceOperation[Unit, GuardedServiceOperation.WhoAmIError, Identity, Nothing, Nothing] {
    def run[F[_, _, _, _, _]](impl: GuardedServiceGen[F]): F[Unit, GuardedServiceOperation.WhoAmIError, Identity, Nothing, Nothing] = impl.whoAmI()
    def ordinal: Int = 1
    def input: Unit = ()
    def endpoint: smithy4s.Endpoint[GuardedServiceOperation,Unit, GuardedServiceOperation.WhoAmIError, Identity, Nothing, Nothing] = WhoAmI
  }
  object WhoAmI extends smithy4s.Endpoint[GuardedServiceOperation,Unit, GuardedServiceOperation.WhoAmIError, Identity, Nothing, Nothing] {
    val schema: OperationSchema[Unit, GuardedServiceOperation.WhoAmIError, Identity, Nothing, Nothing] = Schema.operation(ShapeId("smithy4s.example.guarded", "WhoAmI"))
      .withInput(unit)
      .withError(WhoAmIError.errorSchema)
      .withOutput(Identity.schema)
      .withHints(Hints.dynamic(ShapeId("smithy.api", "http"), smithy4s.Document.obj("method" -> smithy4s.Document.fromString("GET"), "uri" -> smithy4s.Document.fromString("/whoami"), "code" -> smithy4s.Document.fromLong(200L))), Hints.dynamic(ShapeId("smithy.api", "readonly"), smithy4s.Document.obj()))
    def wrap(input: Unit): WhoAmI = WhoAmI()
  }
  sealed trait WhoAmIError extends scala.Product with scala.Serializable { self =>
    @inline final def widen: WhoAmIError = this
    def $ordinal: Int

    object project {
      def denied: Option[Denied] = WhoAmIError.DeniedCase.alt.project.lift(self).map(_.denied)
    }

    def accept[A](visitor: WhoAmIError.Visitor[A]): A = this match {
      case value: WhoAmIError.DeniedCase => visitor.denied(value.denied)
    }
  }
  object WhoAmIError extends ErrorSchema.Companion[WhoAmIError] {

    def denied(denied: Denied): WhoAmIError = DeniedCase(denied)

    val id: ShapeId = ShapeId("smithy4s.example.guarded", "WhoAmIError")

    val hints: Hints = Hints.empty

    final case class DeniedCase(denied: Denied) extends WhoAmIError { final def $ordinal: Int = 0 }

    object DeniedCase {
      val hints: Hints = Hints.empty
      val schema: Schema[WhoAmIError.DeniedCase] = bijection(Denied.schema.addHints(hints), WhoAmIError.DeniedCase(_), _.denied)
      val alt = schema.oneOf[WhoAmIError]("Denied")
    }

    trait Visitor[A] {
      def denied(value: Denied): A
    }

    object Visitor {
      trait Default[A] extends Visitor[A] {
        def default: A
        def denied(value: Denied): A = default
      }
    }

    implicit val schema: Schema[WhoAmIError] = union[WhoAmIError](
      WhoAmIError.DeniedCase.alt,
    ){
      _.$ordinal
    }
    def liftError(throwable: Throwable): Option[WhoAmIError] = throwable match {
      case e: Denied => Some(WhoAmIError.DeniedCase(e))
      case _ => None
    }
    def unliftError(e: WhoAmIError): Throwable = e match {
      case WhoAmIError.DeniedCase(e) => e
    }
  }
  final case class Peek() extends GuardedServiceOperation[Unit, GuardedServiceOperation.PeekError, Identity, Nothing, Nothing] {
    def run[F[_, _, _, _, _]](impl: GuardedServiceGen[F]): F[Unit, GuardedServiceOperation.PeekError, Identity, Nothing, Nothing] = impl.peek()
    def ordinal: Int = 2
    def input: Unit = ()
    def endpoint: smithy4s.Endpoint[GuardedServiceOperation,Unit, GuardedServiceOperation.PeekError, Identity, Nothing, Nothing] = Peek
  }
  object Peek extends smithy4s.Endpoint[GuardedServiceOperation,Unit, GuardedServiceOperation.PeekError, Identity, Nothing, Nothing] {
    val schema: OperationSchema[Unit, GuardedServiceOperation.PeekError, Identity, Nothing, Nothing] = Schema.operation(ShapeId("smithy4s.example.guarded", "Peek"))
      .withInput(unit)
      .withError(PeekError.errorSchema)
      .withOutput(Identity.schema)
      .withHints(Hints.dynamic(ShapeId("smithy.api", "http"), smithy4s.Document.obj("method" -> smithy4s.Document.fromString("GET"), "uri" -> smithy4s.Document.fromString("/peek"), "code" -> smithy4s.Document.fromLong(200L))), Hints.dynamic(ShapeId("smithy.api", "optionalAuth"), smithy4s.Document.obj()), Hints.dynamic(ShapeId("smithy.api", "readonly"), smithy4s.Document.obj()))
    def wrap(input: Unit): Peek = Peek()
  }
  sealed trait PeekError extends scala.Product with scala.Serializable { self =>
    @inline final def widen: PeekError = this
    def $ordinal: Int

    object project {
      def denied: Option[Denied] = PeekError.DeniedCase.alt.project.lift(self).map(_.denied)
    }

    def accept[A](visitor: PeekError.Visitor[A]): A = this match {
      case value: PeekError.DeniedCase => visitor.denied(value.denied)
    }
  }
  object PeekError extends ErrorSchema.Companion[PeekError] {

    def denied(denied: Denied): PeekError = DeniedCase(denied)

    val id: ShapeId = ShapeId("smithy4s.example.guarded", "PeekError")

    val hints: Hints = Hints.empty

    final case class DeniedCase(denied: Denied) extends PeekError { final def $ordinal: Int = 0 }

    object DeniedCase {
      val hints: Hints = Hints.empty
      val schema: Schema[PeekError.DeniedCase] = bijection(Denied.schema.addHints(hints), PeekError.DeniedCase(_), _.denied)
      val alt = schema.oneOf[PeekError]("Denied")
    }

    trait Visitor[A] {
      def denied(value: Denied): A
    }

    object Visitor {
      trait Default[A] extends Visitor[A] {
        def default: A
        def denied(value: Denied): A = default
      }
    }

    implicit val schema: Schema[PeekError] = union[PeekError](
      PeekError.DeniedCase.alt,
    ){
      _.$ordinal
    }
    def liftError(throwable: Throwable): Option[PeekError] = throwable match {
      case e: Denied => Some(PeekError.DeniedCase(e))
      case _ => None
    }
    def unliftError(e: PeekError): Throwable = e match {
      case PeekError.DeniedCase(e) => e
    }
  }
  final case class Ping() extends GuardedServiceOperation[Unit, GuardedServiceOperation.PingError, Identity, Nothing, Nothing] {
    def run[F[_, _, _, _, _]](impl: GuardedServiceGen[F]): F[Unit, GuardedServiceOperation.PingError, Identity, Nothing, Nothing] = impl.ping()
    def ordinal: Int = 3
    def input: Unit = ()
    def endpoint: smithy4s.Endpoint[GuardedServiceOperation,Unit, GuardedServiceOperation.PingError, Identity, Nothing, Nothing] = Ping
  }
  object Ping extends smithy4s.Endpoint[GuardedServiceOperation,Unit, GuardedServiceOperation.PingError, Identity, Nothing, Nothing] {
    val schema: OperationSchema[Unit, GuardedServiceOperation.PingError, Identity, Nothing, Nothing] = Schema.operation(ShapeId("smithy4s.example.guarded", "Ping"))
      .withInput(unit)
      .withError(PingError.errorSchema)
      .withOutput(Identity.schema)
      .withHints(Hints.dynamic(ShapeId("smithy.api", "auth"), smithy4s.Document.array()), Hints.dynamic(ShapeId("smithy.api", "http"), smithy4s.Document.obj("method" -> smithy4s.Document.fromString("GET"), "uri" -> smithy4s.Document.fromString("/ping"), "code" -> smithy4s.Document.fromLong(200L))), Hints.dynamic(ShapeId("smithy.api", "readonly"), smithy4s.Document.obj()))
    def wrap(input: Unit): Ping = Ping()
  }
  sealed trait PingError extends scala.Product with scala.Serializable { self =>
    @inline final def widen: PingError = this
    def $ordinal: Int

    object project {
      def denied: Option[Denied] = PingError.DeniedCase.alt.project.lift(self).map(_.denied)
    }

    def accept[A](visitor: PingError.Visitor[A]): A = this match {
      case value: PingError.DeniedCase => visitor.denied(value.denied)
    }
  }
  object PingError extends ErrorSchema.Companion[PingError] {

    def denied(denied: Denied): PingError = DeniedCase(denied)

    val id: ShapeId = ShapeId("smithy4s.example.guarded", "PingError")

    val hints: Hints = Hints.empty

    final case class DeniedCase(denied: Denied) extends PingError { final def $ordinal: Int = 0 }

    object DeniedCase {
      val hints: Hints = Hints.empty
      val schema: Schema[PingError.DeniedCase] = bijection(Denied.schema.addHints(hints), PingError.DeniedCase(_), _.denied)
      val alt = schema.oneOf[PingError]("Denied")
    }

    trait Visitor[A] {
      def denied(value: Denied): A
    }

    object Visitor {
      trait Default[A] extends Visitor[A] {
        def default: A
        def denied(value: Denied): A = default
      }
    }

    implicit val schema: Schema[PingError] = union[PingError](
      PingError.DeniedCase.alt,
    ){
      _.$ordinal
    }
    def liftError(throwable: Throwable): Option[PingError] = throwable match {
      case e: Denied => Some(PingError.DeniedCase(e))
      case _ => None
    }
    def unliftError(e: PingError): Throwable = e match {
      case PingError.DeniedCase(e) => e
    }
  }
  final case class Slow() extends GuardedServiceOperation[Unit, GuardedServiceOperation.SlowError, Identity, Nothing, Nothing] {
    def run[F[_, _, _, _, _]](impl: GuardedServiceGen[F]): F[Unit, GuardedServiceOperation.SlowError, Identity, Nothing, Nothing] = impl.slow()
    def ordinal: Int = 4
    def input: Unit = ()
    def endpoint: smithy4s.Endpoint[GuardedServiceOperation,Unit, GuardedServiceOperation.SlowError, Identity, Nothing, Nothing] = Slow
  }
  object Slow extends smithy4s.Endpoint[GuardedServiceOperation,Unit, GuardedServiceOperation.SlowError, Identity, Nothing, Nothing] {
    val schema: OperationSchema[Unit, GuardedServiceOperation.SlowError, Identity, Nothing, Nothing] = Schema.operation(ShapeId("smithy4s.example.guarded", "Slow"))
      .withInput(unit)
      .withError(SlowError.errorSchema)
      .withOutput(Identity.schema)
      .withHints(Hints.dynamic(ShapeId("smithy.api", "auth"), smithy4s.Document.array()), Hints.dynamic(ShapeId("smithy.api", "http"), smithy4s.Document.obj("method" -> smithy4s.Document.fromString("GET"), "uri" -> smithy4s.Document.fromString("/slow"), "code" -> smithy4s.Document.fromLong(200L))), Hints.dynamic(ShapeId("smithy.api", "readonly"), smithy4s.Document.obj()))
    def wrap(input: Unit): Slow = Slow()
  }
  sealed trait SlowError extends scala.Product with scala.Serializable { self =>
    @inline final def widen: SlowError = this
    def $ordinal: Int

    object project {
      def denied: Option[Denied] = SlowError.DeniedCase.alt.project.lift(self).map(_.denied)
    }

    def accept[A](visitor: SlowError.Visitor[A]): A = this match {
      case value: SlowError.DeniedCase => visitor.denied(value.denied)
    }
  }
  object SlowError extends ErrorSchema.Companion[SlowError] {

    def denied(denied: Denied): SlowError = DeniedCase(denied)

    val id: ShapeId = ShapeId("smithy4s.example.guarded", "SlowError")

    val hints: Hints = Hints.empty

    final case class DeniedCase(denied: Denied) extends SlowError { final def $ordinal: Int = 0 }

    object DeniedCase {
      val hints: Hints = Hints.empty
      val schema: Schema[SlowError.DeniedCase] = bijection(Denied.schema.addHints(hints), SlowError.DeniedCase(_), _.denied)
      val alt = schema.oneOf[SlowError]("Denied")
    }

    trait Visitor[A] {
      def denied(value: Denied): A
    }

    object Visitor {
      trait Default[A] extends Visitor[A] {
        def default: A
        def denied(value: Denied): A = default
      }
    }

    implicit val schema: Schema[SlowError] = union[SlowError](
      SlowError.DeniedCase.alt,
    ){
      _.$ordinal
    }
    def liftError(throwable: Throwable): Option[SlowError] = throwable match {
      case e: Denied => Some(SlowError.DeniedCase(e))
      case _ => None
    }
    def unliftError(e: SlowError): Throwable = e match {
      case SlowError.DeniedCase(e) => e
    }
  }
  final case class WithKey() extends GuardedServiceOperation[Unit, GuardedServiceOperation.WithKeyError, Identity, Nothing, Nothing] {
    def run[F[_, _, _, _, _]](impl: GuardedServiceGen[F]): F[Unit, GuardedServiceOperation.WithKeyError, Identity, Nothing, Nothing] = impl.withKey()
    def ordinal: Int = 5
    def input: Unit = ()
    def endpoint: smithy4s.Endpoint[GuardedServiceOperation,Unit, GuardedServiceOperation.WithKeyError, Identity, Nothing, Nothing] = WithKey
  }
  object WithKey extends smithy4s.Endpoint[GuardedServiceOperation,Unit, GuardedServiceOperation.WithKeyError, Identity, Nothing, Nothing] {
    val schema: OperationSchema[Unit, GuardedServiceOperation.WithKeyError, Identity, Nothing, Nothing] = Schema.operation(ShapeId("smithy4s.example.guarded", "WithKey"))
      .withInput(unit)
      .withError(WithKeyError.errorSchema)
      .withOutput(Identity.schema)
      .withHints(Hints.dynamic(ShapeId("smithy.api", "auth"), smithy4s.Document.array(smithy4s.Document.fromString("smithy.api#httpApiKeyAuth"))), Hints.dynamic(ShapeId("smithy.api", "http"), smithy4s.Document.obj("method" -> smithy4s.Document.fromString("GET"), "uri" -> smithy4s.Document.fromString("/key"), "code" -> smithy4s.Document.fromLong(200L))), Hints.dynamic(ShapeId("smithy.api", "readonly"), smithy4s.Document.obj()))
    def wrap(input: Unit): WithKey = WithKey()
  }
  sealed trait WithKeyError extends scala.Product with scala.Serializable { self =>
    @inline final def widen: WithKeyError = this
    def $ordinal: Int

    object project {
      def denied: Option[Denied] = WithKeyError.DeniedCase.alt.project.lift(self).map(_.denied)
    }

    def accept[A](visitor: WithKeyError.Visitor[A]): A = this match {
      case value: WithKeyError.DeniedCase => visitor.denied(value.denied)
    }
  }
  object WithKeyError extends ErrorSchema.Companion[WithKeyError] {

    def denied(denied: Denied): WithKeyError = DeniedCase(denied)

    val id: ShapeId = ShapeId("smithy4s.example.guarded", "WithKeyError")

    val hints: Hints = Hints.empty

    final case class DeniedCase(denied: Denied) extends WithKeyError { final def $ordinal: Int = 0 }

    object DeniedCase {
      val hints: Hints = Hints.empty
      val schema: Schema[WithKeyError.DeniedCase] = bijection(Denied.schema.addHints(hints), WithKeyError.DeniedCase(_), _.denied)
      val alt = schema.oneOf[WithKeyError]("Denied")
    }

    trait Visitor[A] {
      def denied(value: Denied): A
    }

    object Visitor {
      trait Default[A] extends Visitor[A] {
        def default: A
        def denied(value: Denied): A = default
      }
    }

    implicit val schema: Schema[WithKeyError] = union[WithKeyError](
      WithKeyError.DeniedCase.alt,
    ){
      _.$ordinal
    }
    def liftError(throwable: Throwable): Option[WithKeyError] = throwable match {
      case e: Denied => Some(WithKeyError.DeniedCase(e))
      case _ => None
    }
    def unliftError(e: WithKeyError): Throwable = e match {
      case WithKeyError.DeniedCase(e) => e
    }
  }
  final case class WithBasic() extends GuardedServiceOperation[Unit, GuardedServiceOperation.WithBasicError, Identity, Nothing, Nothing] {
    def run[F[_, _, _, _, _]](impl: GuardedServiceGen[F]): F[Unit, GuardedServiceOperation.WithBasicError, Identity, Nothing, Nothing] = impl.withBasic()
    def ordinal: Int = 6
    def input: Unit = ()
    def endpoint: smithy4s.Endpoint[GuardedServiceOperation,Unit, GuardedServiceOperation.WithBasicError, Identity, Nothing, Nothing] = WithBasic
  }
  object WithBasic extends smithy4s.Endpoint[GuardedServiceOperation,Unit, GuardedServiceOperation.WithBasicError, Identity, Nothing, Nothing] {
    val schema: OperationSchema[Unit, GuardedServiceOperation.WithBasicError, Identity, Nothing, Nothing] = Schema.operation(ShapeId("smithy4s.example.guarded", "WithBasic"))
      .withInput(unit)
      .withError(WithBasicError.errorSchema)
      .withOutput(Identity.schema)
      .withHints(Hints.dynamic(ShapeId("smithy.api", "auth"), smithy4s.Document.array(smithy4s.Document.fromString("smithy.api#httpBasicAuth"))), Hints.dynamic(ShapeId("smithy.api", "http"), smithy4s.Document.obj("method" -> smithy4s.Document.fromString("GET"), "uri" -> smithy4s.Document.fromString("/basic"), "code" -> smithy4s.Document.fromLong(200L))), Hints.dynamic(ShapeId("smithy.api", "readonly"), smithy4s.Document.obj()))
    def wrap(input: Unit): WithBasic = WithBasic()
  }
  sealed trait WithBasicError extends scala.Product with scala.Serializable { self =>
    @inline final def widen: WithBasicError = this
    def $ordinal: Int

    object project {
      def denied: Option[Denied] = WithBasicError.DeniedCase.alt.project.lift(self).map(_.denied)
    }

    def accept[A](visitor: WithBasicError.Visitor[A]): A = this match {
      case value: WithBasicError.DeniedCase => visitor.denied(value.denied)
    }
  }
  object WithBasicError extends ErrorSchema.Companion[WithBasicError] {

    def denied(denied: Denied): WithBasicError = DeniedCase(denied)

    val id: ShapeId = ShapeId("smithy4s.example.guarded", "WithBasicError")

    val hints: Hints = Hints.empty

    final case class DeniedCase(denied: Denied) extends WithBasicError { final def $ordinal: Int = 0 }

    object DeniedCase {
      val hints: Hints = Hints.empty
      val schema: Schema[WithBasicError.DeniedCase] = bijection(Denied.schema.addHints(hints), WithBasicError.DeniedCase(_), _.denied)
      val alt = schema.oneOf[WithBasicError]("Denied")
    }

    trait Visitor[A] {
      def denied(value: Denied): A
    }

    object Visitor {
      trait Default[A] extends Visitor[A] {
        def default: A
        def denied(value: Denied): A = default
      }
    }

    implicit val schema: Schema[WithBasicError] = union[WithBasicError](
      WithBasicError.DeniedCase.alt,
    ){
      _.$ordinal
    }
    def liftError(throwable: Throwable): Option[WithBasicError] = throwable match {
      case e: Denied => Some(WithBasicError.DeniedCase(e))
      case _ => None
    }
    def unliftError(e: WithBasicError): Throwable = e match {
      case WithBasicError.DeniedCase(e) => e
    }
  }
  final case class PutThing(input: PutThingInput) extends GuardedServiceOperation[PutThingInput, GuardedServiceOperation.PutThingError, Attempts, Nothing, Nothing] {
    def run[F[_, _, _, _, _]](impl: GuardedServiceGen[F]): F[PutThingInput, GuardedServiceOperation.PutThingError, Attempts, Nothing, Nothing] = impl.putThing(input.id)
    def ordinal: Int = 7
    def endpoint: smithy4s.Endpoint[GuardedServiceOperation,PutThingInput, GuardedServiceOperation.PutThingError, Attempts, Nothing, Nothing] = PutThing
  }
  object PutThing extends smithy4s.Endpoint[GuardedServiceOperation,PutThingInput, GuardedServiceOperation.PutThingError, Attempts, Nothing, Nothing] {
    val schema: OperationSchema[PutThingInput, GuardedServiceOperation.PutThingError, Attempts, Nothing, Nothing] = Schema.operation(ShapeId("smithy4s.example.guarded", "PutThing"))
      .withInput(PutThingInput.schema)
      .withError(PutThingError.errorSchema)
      .withOutput(Attempts.schema)
      .withHints(Hints.dynamic(ShapeId("smithy.api", "auth"), smithy4s.Document.array()), Hints.dynamic(ShapeId("smithy.api", "http"), smithy4s.Document.obj("method" -> smithy4s.Document.fromString("PUT"), "uri" -> smithy4s.Document.fromString("/thing/{id}"), "code" -> smithy4s.Document.fromLong(200L))), Hints.dynamic(ShapeId("smithy.api", "idempotent"), smithy4s.Document.obj()))
    def wrap(input: PutThingInput): PutThing = PutThing(input)
  }
  sealed trait PutThingError extends scala.Product with scala.Serializable { self =>
    @inline final def widen: PutThingError = this
    def $ordinal: Int

    object project {
      def denied: Option[Denied] = PutThingError.DeniedCase.alt.project.lift(self).map(_.denied)
    }

    def accept[A](visitor: PutThingError.Visitor[A]): A = this match {
      case value: PutThingError.DeniedCase => visitor.denied(value.denied)
    }
  }
  object PutThingError extends ErrorSchema.Companion[PutThingError] {

    def denied(denied: Denied): PutThingError = DeniedCase(denied)

    val id: ShapeId = ShapeId("smithy4s.example.guarded", "PutThingError")

    val hints: Hints = Hints.empty

    final case class DeniedCase(denied: Denied) extends PutThingError { final def $ordinal: Int = 0 }

    object DeniedCase {
      val hints: Hints = Hints.empty
      val schema: Schema[PutThingError.DeniedCase] = bijection(Denied.schema.addHints(hints), PutThingError.DeniedCase(_), _.denied)
      val alt = schema.oneOf[PutThingError]("Denied")
    }

    trait Visitor[A] {
      def denied(value: Denied): A
    }

    object Visitor {
      trait Default[A] extends Visitor[A] {
        def default: A
        def denied(value: Denied): A = default
      }
    }

    implicit val schema: Schema[PutThingError] = union[PutThingError](
      PutThingError.DeniedCase.alt,
    ){
      _.$ordinal
    }
    def liftError(throwable: Throwable): Option[PutThingError] = throwable match {
      case e: Denied => Some(PutThingError.DeniedCase(e))
      case _ => None
    }
    def unliftError(e: PutThingError): Throwable = e match {
      case PutThingError.DeniedCase(e) => e
    }
  }
}

