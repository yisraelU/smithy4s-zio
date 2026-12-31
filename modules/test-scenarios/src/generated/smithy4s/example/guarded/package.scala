package smithy4s.example

package object guarded {
  type GuardedService[F[_]] = smithy4s.kinds.FunctorAlgebra[GuardedServiceGen, F]
  val GuardedService = GuardedServiceGen
  type SchemeKeyService[F[_]] = smithy4s.kinds.FunctorAlgebra[SchemeKeyServiceGen, F]
  val SchemeKeyService = SchemeKeyServiceGen
  type QueryKeyService[F[_]] = smithy4s.kinds.FunctorAlgebra[QueryKeyServiceGen, F]
  val QueryKeyService = QueryKeyServiceGen


}