plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "dev.pioogle.discover"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.pioogle.discover"
        minSdk = 26
        targetSdk = 34
        versionCode = 30
        versionName = "0.21.0"
        // Adres Edge API (workers/api). Lokalnie: -PpioogleApi=http://10.0.2.2:8787
        val api = (project.findProperty("pioogleApi") as String?) ?: "https://pioogle-api.pioogle.workers.dev"
        buildConfigField("String", "API_BASE", "\"$api\"")
        // Repozytorium, z ktorego aplikacja bierze aktualizacje (GitHub Releases).
        val repo = (project.findProperty("pioogleRepo") as String?) ?: "pi0trdotsys/pioogle-discover"
        buildConfigField("String", "UPDATE_REPO", "\"$repo\"")
    }
    // Podpis wydania: klucz i hasla z zmiennych srodowiskowych (CI) albo z -P... (lokalnie). Nigdy z repo.
    // Bez klucza `assembleRelease` daje niepodpisany APK – celowo nie podpisujemy kluczem debug, zeby przypadkiem
    // nie wydac pliku, ktorego pozniej nie da sie zaktualizowac wlasciwym kluczem.
    val keystorePath = (System.getenv("PIOOGLE_KEYSTORE") ?: project.findProperty("pioogleKeystore") as String?)
    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("PIOOGLE_KEYSTORE_PASSWORD") ?: project.findProperty("pioogleKeystorePassword") as String?
                keyAlias = System.getenv("PIOOGLE_KEY_ALIAS") ?: project.findProperty("pioogleKeyAlias") as String?
                keyPassword = System.getenv("PIOOGLE_KEY_PASSWORD") ?: project.findProperty("pioogleKeyPassword") as String?
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystorePath != null) signingConfig = signingConfigs.getByName("release")
        }
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
    buildFeatures {
        aidl = true
        buildConfig = true
        compose = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("androidx.core:core-splashscreen:1.2.0")
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.glance:glance-material3:1.1.1")
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.2.0")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    // Testy jednostkowe na JVM. android.jar w testach to atrapy, wiec org.json i XmlPullParser dostarczamy prawdziwe.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("net.sf.kxml:kxml2:2.3.0")
}

/**
 * Lista zrodel z migracji D1 -> `src/main/assets/sources_fallback.json`.
 *
 * Aplikacja bez sieci nie ma skad wziac listy serwisow (a bez niej panel ustawien
 * i filtr zrodel sa puste), wiec pakujemy ja w APK. Zrodlo prawdy to migracje
 * `workers/api/migrations` (pliki `.sql`) – dzieki temu plik w APK zawsze zgadza sie z API,
 * a nowe zrodlo dodane w migracji trafia do fallbacku przy najblizszym buildzie.
 *
 * Zadanie czyta INSERT-y i usuwa to, co kasuja DELETE-y (migracje maja historyczne
 * kasowania zrodel), a wynik sortuje po nazwie – tak jak `/v1/sources`.
 */
val generateSourcesFallback by tasks.registering {
    group = "build"
    description = "Generuje assets/sources_fallback.json z migracji D1."

    val migrationsDir = layout.projectDirectory.dir("../../workers/api/migrations")
    val outFile = layout.projectDirectory.file("src/main/assets/sources_fallback.json")
    inputs.dir(migrationsDir)
    outputs.file(outFile)

    doLast {
        val sql = Regex("""--[^\n]*""")
        // Po odcieciu komentarzy sklejamy caly plik i dzielimy na zdania po `;`
        // (poza cudzyslowami) – dzieki temu INSERT-y wielowierszowe dzialaja tez,
        // gdy ktos je kiedys przelamie.
        fun statements(text: String): List<String> {
            val clean = sql.replace(text, "")
            val out = mutableListOf<String>()
            val sb = StringBuilder()
            var inStr = false
            for (ch in clean) {
                when {
                    ch == '\'' -> { inStr = !inStr; sb.append(ch) }
                    ch == ';' && !inStr -> { out += sb.toString(); sb.setLength(0) }
                    else -> sb.append(ch)
                }
            }
            if (sb.isNotBlank()) out += sb.toString()
            return out.map { it.replace(Regex("\\s+"), " ").trim() }.filter { it.isNotEmpty() }
        }

        fun unquote(s: String) = s.trim().removePrefix("'").removeSuffix("'").replace("''", "'")
        fun splitTopLevel(inner: String): List<String> {
            val out = mutableListOf<String>()
            val sb = StringBuilder()
            var inStr = false
            for (ch in inner) {
                when {
                    ch == '\'' -> { inStr = !inStr; sb.append(ch) }
                    ch == ',' && !inStr -> { out += sb.toString(); sb.setLength(0) }
                    else -> sb.append(ch)
                }
            }
            if (sb.isNotBlank()) out += sb.toString()
            return out.map { it.trim() }.filter { it.isNotEmpty() }
        }

        // Kolejnosc: id -> (name, topic, lang). INSERT OR IGNORE = pierwszy zapis wygrywa.
        val byId = linkedMapOf<String, Triple<String, String, String>>()
        var deletes = 0

        for (file in migrationsDir.asFile.listFiles { f -> f.extension == "sql" }?.sortedBy { it.name } ?: emptyList()) {
            for (stmt in statements(file.readText(Charsets.UTF_8))) {
                val insert = Regex(
                    """^INSERT OR IGNORE INTO\s+sources\s*\(([^)]*)\)\s*VALUES\s*(.+)$""",
                    RegexOption.IGNORE_CASE,
                ).find(stmt)
                if (insert != null) {
                    val cols = splitTopLevel(insert.groupValues[1]).map { it.lowercase() }
                    val iId = cols.indexOf("id"); val iName = cols.indexOf("name")
                    val iTopic = cols.indexOf("default_topic"); val iLang = cols.indexOf("lang")
                    require(iId >= 0 && iName >= 0 && iTopic >= 0 && iLang >= 0) {
                        "${file.name}: nieznana kolumna w INSERT sources: $cols"
                    }
                    val tupleRe = Regex("""\(([^()]*)\)""")
                    for (t in tupleRe.findAll(insert.groupValues[2])) {
                        val v = splitTopLevel(t.groupValues[1]).map { unquote(it) }
                        // INSERT OR IGNORE: pierwszy wpis wygrywa (tak jak w bazie).
                        byId.putIfAbsent(v[iId], Triple(v[iName], v[iTopic], v[iLang]))
                    }
                    continue
                }
                val del = Regex("""^DELETE\s+FROM\s+sources\s+WHERE\s+id\s+IN\s*\(([^)]*)\)\s*$""", RegexOption.IGNORE_CASE)
                    .find(stmt)
                if (del != null) {
                    splitTopLevel(del.groupValues[1]).map { unquote(it) }.forEach { byId.remove(it) }
                    deletes++
                }
            }
        }

        require(byId.isNotEmpty()) { "Nie znaleziono zadnego zrodla w migracjach $migrationsDir" }

        fun esc(s: String) = buildString {
            for (ch in s) when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch < ' ') append("\\u%04x".format(ch.code)) else append(ch)
            }
        }
        val json = buildString {
            append("{\n  \"sources\": [\n")
            byId.entries
                .sortedBy { it.value.first }
                .forEachIndexed { i, (id, t) ->
                    append("    {\"id\":\"").append(esc(id))
                    append("\",\"name\":\"").append(esc(t.first))
                    append("\",\"defaultTopic\":\"").append(esc(t.second))
                    append("\",\"lang\":\"").append(esc(t.third)).append("\"}")
                    if (i < byId.size - 1) append(',')
                    append('\n')
                }
            append("  ]\n}\n")
        }
        outFile.asFile.parentFile.mkdirs()
        outFile.asFile.writeText(json, Charsets.UTF_8)
        logger.lifecycle("sources_fallback.json: ${byId.size} zrodel (${deletes} usuniec) -> ${outFile.asFile}")
    }
}

// Fallback musi istniec PRZED scaleniem zasobow, inaczej APK dostalby stara liste.
tasks.matching { it.name == "preBuild" || (it.name.startsWith("merge") && it.name.endsWith("Assets")) }
    .configureEach { dependsOn(generateSourcesFallback) }
