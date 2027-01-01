package smithy4s.zio.http.middleware

import smithy4s.http.HttpContractError
import zio.http.Status

sealed trait Outcome {
  def label: String
}

object Outcome {
  final case class Success(status: Status) extends Outcome {
    val label = "success"
  }
  final case class ErrorResponse(status: Status) extends Outcome {
    val label = "error_response"
  }
  final case class DeclaredError(error: Throwable) extends Outcome {
    val label = "declared_error"
  }
  final case class InvalidRequest(error: HttpContractError) extends Outcome {
    val label = "invalid_request"
  }
  final case class Failure(error: Throwable) extends Outcome {
    val label = "failure"
  }
}
