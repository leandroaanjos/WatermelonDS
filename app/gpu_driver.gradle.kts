import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import java.util.zip.ZipFile

val driverFolder = file("gpu_driver")
val driverPackage = providers.gradleProperty("gpuDriver").orNull?.let { value ->
    if (value.isBlank() || value == "none") null
    else file(value).also { if (!it.isFile) throw GradleException("gpuDriver: no such file: $it") }
} ?: driverFolder.listFiles { f: File -> f.isFile && f.extension == "zip" }.orEmpty().singleOrNull()

tasks.register("injectGpuDriver") {
    val output = layout.buildDirectory.dir("generated/gpuDriver").get().asFile
    inputs.property("package", driverPackage?.path ?: "none")
    driverPackage?.let { inputs.file(it) }
    outputs.dir(output)
    doLast {
        output.deleteRecursively()
        if (driverPackage == null) {
            logger.lifecycle("GPU driver in the app: none")
            return@doLast
        }
        val jni = output.resolve("jniLibs/arm64-v8a").apply { mkdirs() }
        val assets = output.resolve("assets/gpu_driver").apply { mkdirs() }
        ZipFile(driverPackage).use { zip ->
            fun read(name: String): ByteArray = zip.getEntry(name)?.let { zip.getInputStream(it).use { s -> s.readBytes() } }
                ?: throw GradleException("GPU driver package has no $name")
            val metadata = (JsonSlurper().parse(read("meta.json")) as Map<*, *>).toMutableMap()
            val name = metadata["name"] as? String ?: throw GradleException("GPU driver meta.json has no name")
            val library = metadata["libraryName"] as? String ?: throw GradleException("GPU driver meta.json has no libraryName")
            val code = read(library)
            if (code.size < 20 || code[0] != 0x7F.toByte() || code[1] != 'E'.code.toByte() || code[4] != 2.toByte() || code[18] != 0xB7.toByte() || code[19] != 0.toByte())
                throw GradleException("$library is not an arm64 ELF library")
            val installedName = if (library.startsWith("lib")) library else "lib$library"
            if (!installedName.endsWith(".so") || installedName.contains('/')) throw GradleException("invalid Vulkan library name: $library")
            metadata["libraryName"] = installedName
            jni.resolve(installedName).writeBytes(code)
            assets.resolve("meta.json").writeText(JsonOutput.prettyPrint(JsonOutput.toJson(metadata)) + "\n")
            logger.lifecycle("GPU driver in the app: $name")
        }
    }
}

tasks.named("preBuild") { dependsOn("injectGpuDriver") }
