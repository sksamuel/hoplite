plugins {
   id("kotlin-conventions")
   application
   id("com.sksamuel.hoplite.compiler")
}

dependencies {
   implementation(projects.hopliteCore)
   implementation(projects.hopliteYaml)
}

application {
   mainClass.set("com.sksamuel.hoplite.benchmark.MainKt")
}

// prints the runtime classpath so the cold-start script can launch fresh JVMs without gradle overhead
tasks.register("printClasspath") {
   val cp = sourceSets.main.map { it.runtimeClasspath }
   dependsOn(tasks.classes, cp)
   doLast { println("CP=" + cp.get().asPath) }
}
