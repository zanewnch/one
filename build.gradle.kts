import java.util.Properties

plugins {
	java
	alias(libs.plugins.spring.boot)
	alias(libs.plugins.spring.dependency.management)
	alias(libs.plugins.jooq.codegen)
}

group = "com.flow"
version = "0.0.1-SNAPSHOT"
description = "Basic Spring Boot template"

java {
	toolchain {
		languageVersion = JavaLanguageVersion.of(25)
	}
}

repositories {
	mavenCentral()
}

dependencies {
	implementation(libs.spring.boot.starter.jooq)
	implementation(libs.spring.boot.starter.json)
	implementation(libs.spring.boot.starter.security)
	implementation(libs.spring.boot.starter.validation)
	implementation(libs.spring.boot.starter.webmvc)
	implementation(libs.springdoc.openapi.starter.webmvc.ui)
	implementation(libs.sqlite.jdbc)
	implementation(libs.spring.boot.starter.flyway)

	compileOnly(libs.lombok)
	annotationProcessor(libs.lombok)

	runtimeOnly(libs.postgresql)
	runtimeOnly(libs.flyway.database.postgresql)
	jooqCodegen(libs.postgresql)

	developmentOnly(libs.spring.boot.devtools)
	testRuntimeOnly(libs.h2)

	testCompileOnly(libs.lombok)
	testAnnotationProcessor(libs.lombok)
	testImplementation(libs.spring.boot.starter.security.test)
	testImplementation(libs.spring.boot.starter.security.test)
	testImplementation(libs.spring.boot.starter.webmvc.test)
	testRuntimeOnly(libs.junit.platform.launcher)
}

val envProps = Properties().apply {
	val envFile = project.file(".env")
	if (envFile.isFile) {
		envFile.inputStream().use { load(it) }
	}
}

fun dbConfig(key: String, default: String): String =
	System.getenv(key) ?: envProps.getProperty(key) ?: default

jooq {
	configuration {
		jdbc {
			driver = "org.postgresql.Driver"
			url = "jdbc:postgresql://localhost:${dbConfig("POSTGRES_PORT", "5432")}/${dbConfig("POSTGRES_DB", "one")}"
			user = dbConfig("POSTGRES_USER", "one")
			password = dbConfig("POSTGRES_PASSWORD", "one")
		}
		generator {
			name = "org.jooq.codegen.DefaultGenerator"
			database {
				name = "org.jooq.meta.postgres.PostgresDatabase"
				schemata {
					schema {
						inputSchema = "auth"
					}
					schema {
						inputSchema = "rag"
					}
					schema {
						inputSchema = "stock"
					}
					schema {
						inputSchema = "auth"
					}
				}
			}
			target {
				packageName = "com.flow.one.jooq"
				directory = "build/generated-sources/jooq"
			}
		}
	}
}

/* 加入 generated Sources */
sourceSets["main"].java.srcDir("build/generated-sources/jooq")

tasks.withType<Test> {
	useJUnitPlatform()
}
