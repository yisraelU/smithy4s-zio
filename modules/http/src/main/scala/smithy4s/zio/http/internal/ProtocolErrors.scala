package smithy4s.zio.http.internal

import smithy4s.{ShapeTag, UnsupportedProtocolError}

private[http] object ProtocolErrors {

  /**
   * Attaches an explanation of the mismatch, and how to fix it, as the
   * cause of the error.
   */
  def enrich[Alg[_[_, _, _, _, _]], P](
      original: UnsupportedProtocolError,
      service: smithy4s.Service[Alg],
      protocolTag: ShapeTag[P],
      isClient: Boolean
  ): UnsupportedProtocolError = {
    val serviceName = service.id.name
    val expectedProtocol = protocolTag.id
    val componentType = if (isClient) "client" else "server"
    val enrichedMessage =
      s"""
         |━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
         |❌ Protocol Mismatch: Cannot build $componentType for service '$serviceName'
         |━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
         |
         |Expected protocol: ${expectedProtocol.show}
         |
         |${original.getMessage}
         |
         |💡 How to fix:
         |  1. Add the protocol annotation to your Smithy service:
         |
         |     use ${expectedProtocol.namespace}#${expectedProtocol.name}
         |
         |     @${expectedProtocol.name}
         |     service $serviceName {
         |       version: "1.0.0"
         |       operations: [YourOperations]
         |     }
         |
         |  2. Or use a different builder that matches your service's actual protocol
         |
         |📚 Docs: https://yisraelu.github.io/smithy4s-zio/
         |━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
         |""".stripMargin

    val enriched = new UnsupportedProtocolError(service, protocolTag)
    enriched.initCause(new Exception(enrichedMessage, original))
    enriched
  }
}
