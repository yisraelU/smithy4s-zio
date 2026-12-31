package smithy4s.zio.http

import java.util.Properties

package object swagger {

  private lazy val swaggerUiVersion: String = {
    val properties = new Properties()
    val stream = classOf[Docs].getClassLoader.getResourceAsStream(
      "META-INF/maven/org.webjars.npm/swagger-ui-dist/pom.properties"
    )
    try properties.load(stream)
    finally stream.close()
    properties.getProperty("version")
  }

  lazy val docs: Docs = new Docs(
    "docs",
    s"META-INF/resources/webjars/swagger-ui-dist/$swaggerUiVersion"
  )
}
