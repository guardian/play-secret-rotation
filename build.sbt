import ReleaseTransformations.*
import sbtversionpolicy.withsbtrelease.ReleaseVersion.fromAggregatedAssessedCompatibilityWithLatestRelease

lazy val baseSettings = Seq(
  scalaVersion := "2.13.18",
  crossScalaVersions := Seq(scalaVersion.value, "3.3.8"),
  organization := "com.gu.play-secret-rotation",
  licenses := Seq(License.Apache2),
  scalacOptions ++= Seq("-deprecation", "-unchecked", "-release:11"),
  Test / testOptions +=
    Tests.Argument(TestFrameworks.ScalaTest,"-u", s"test-results/scala-${scalaVersion.value}", "-o")
)

val jacksonOverride = "com.fasterxml.jackson.core" % "jackson-core" % "2.23.0"
val jacksonDatabindOverride = "com.fasterxml.jackson.core" % "jackson-databind" % "2.23.0"

// CVE-2026-102554: uncontrolled memory allocation during deserialisation.
val guavaOverride = "com.google.guava" % "guava" % "33.7.2-jre"

lazy val core =
  project.settings(baseSettings).settings(
    libraryDependencies ++= Seq(
      "com.github.blemale" %% "scaffeine" % "5.3.0",
      "com.typesafe.scala-logging" %% "scala-logging" % "3.9.6",
      "org.threeten" % "threeten-extra" % "1.10.0",
      "org.scalatest" %% "scalatest" % "3.2.20" % Test,
    )
  )

lazy val `aws-parameterstore-secret-supplier-base` =
  project.in(file("aws-parameterstore/secret-supplier")).settings(baseSettings).dependsOn(core)

val awsSdkForVersion = Map(
  2 -> "software.amazon.awssdk" % "ssm" % "2.57.13"
)

def awsParameterStoreWithSdkVersion(version: Int)=
  Project(s"aws-parameterstore-sdk-v$version", file(s"aws-parameterstore/secret-supplier/aws-sdk-v$version"))
  .settings(baseSettings)
  .dependsOn(`aws-parameterstore-secret-supplier-base`)
  .settings(libraryDependencies += awsSdkForVersion(version))

lazy val `aws-parameterstore-sdk-v2` = awsParameterStoreWithSdkVersion(2)

lazy val `aws-parameterstore-lambda` = project.in(file("aws-parameterstore/lambda"))
  .settings(baseSettings).dependsOn(`secret-generator`).settings(
  libraryDependencies ++= Seq(
    "com.amazonaws" % "aws-lambda-java-core" % "1.4.0",
    "com.amazonaws" % "aws-lambda-java-events" % "3.16.1",
    awsSdkForVersion(2),
    jacksonOverride,
    jacksonDatabindOverride,
  )
)

lazy val `secret-generator` = project.settings(baseSettings)

val exactPlayVersions = Map(
  "30" -> "org.playframework" %% "play" % "3.0.12"
)

def playVersion(majorMinorVersion: String)= {
  Project(s"play-v$majorMinorVersion", file(s"play/play-v$majorMinorVersion"))
    .settings(baseSettings)
    .dependsOn(core)
    .settings(libraryDependencies ++= Seq(
      exactPlayVersions(majorMinorVersion),
      jacksonOverride,
      jacksonDatabindOverride,
      guavaOverride
    ))
}

lazy val `play-v30` = playVersion("30")


lazy val `play-secret-rotation-root` = (project in file("."))
  .aggregate(
    core,
    `play-v30`,
    `aws-parameterstore-secret-supplier-base`,
    `aws-parameterstore-sdk-v2`,
    `secret-generator`,
    `aws-parameterstore-lambda`
  )
  .settings(baseSettings).settings(
  publish / skip := true,
  releaseVersion := fromAggregatedAssessedCompatibilityWithLatestRelease().value,
  releaseCrossBuild := true, // true if you cross-build the project for multiple Scala versions
  releaseProcess := Seq[ReleaseStep](
    checkSnapshotDependencies,
    inquireVersions,
    runClean,
    runTest,
    setReleaseVersion,
    commitReleaseVersion,
    tagRelease,
    setNextVersion,
    commitNextVersion
  )
)
