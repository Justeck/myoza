// Shared signing + local secrets loader. Secrets live OUTSIDE the repo in ~/.myoza/.
import java.util.Properties

val myozaHome = File(System.getProperty("user.home"), ".myoza")
fun loadProps(name: String): Properties = Properties().apply {
    val f = File(myozaHome, name)
    if (f.exists()) f.inputStream().use { load(it) }
}
extra["myozaSigning"] = loadProps("signing.properties")
extra["myozaSecrets"] = loadProps("secrets.properties")
extra["myozaHome"] = myozaHome
