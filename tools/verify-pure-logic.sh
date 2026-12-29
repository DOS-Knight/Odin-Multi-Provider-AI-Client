#!/usr/bin/env bash
# Compiles the dependency-free ("pure logic") sources with the Kotlin compiler bundled in a Gradle distribution and runs
# their JUnit-style tests with a tiny shim. This is NOT an Android build: it proves nothing about Compose, Room, Hilt,
# Android APIs or native libraries.
#
# Gradle libs are located (first match wins): $GRADLE_LIB, $GRADLE_HOME/lib, the `gradle` on PATH, /opt/gradle-*/lib,
# ~/.gradle/wrapper/dists/*/*/gradle-*/lib. Exit code is non-zero on a compile error, a failed test, a missing test class,
# or any mismatch between executed and expected test counts.
set -euo pipefail
cd "$(dirname "$0")/.."

find_lib() {
  local c
  [ -n "${GRADLE_LIB:-}" ] && { echo "$GRADLE_LIB"; return; }
  [ -n "${GRADLE_HOME:-}" ] && [ -d "$GRADLE_HOME/lib" ] && { echo "$GRADLE_HOME/lib"; return; }
  if command -v gradle >/dev/null 2>&1; then c=$(dirname "$(dirname "$(readlink -f "$(command -v gradle)")")")/lib; [ -d "$c" ] && { echo "$c"; return; }; fi
  for c in /opt/gradle-*/lib "$HOME"/.gradle/wrapper/dists/*/*/gradle-*/lib; do [ -d "$c" ] && ls "$c"/kotlin-compiler-embeddable-*.jar >/dev/null 2>&1 && { echo "$c"; return; }; done
  return 1
}
L=$(find_lib) || { echo "ERROR: no Gradle installation found. Set GRADLE_LIB=<gradle>/lib (a folder containing kotlin-compiler-embeddable-*.jar), e.g. run the wrapper once (./gradlew --version) and use ~/.gradle/wrapper/dists/gradle-*/*/gradle-*/lib." >&2; exit 2; }
K=$(ls "$L"/kotlin-compiler-embeddable-*.jar 2>/dev/null | head -1) || true
STD=$(ls "$L"/kotlin-stdlib-2*.jar 2>/dev/null | head -1) || true
COR=$(ls "$L"/kotlinx-coroutines-core-jvm-*.jar 2>/dev/null | head -1) || true
for need in "$K" "$STD" "$COR"; do
  [ -n "$need" ] && [ -f "$need" ] || { echo "ERROR: $L lacks kotlin-compiler-embeddable, kotlin-stdlib-2* or kotlinx-coroutines-core-jvm jars; point GRADLE_LIB at a full Gradle 8.x lib folder." >&2; exit 2; }
done
command -v javac >/dev/null && command -v java >/dev/null || { echo "ERROR: a JDK (javac, java) is required." >&2; exit 2; }
echo "using Gradle libs: $L"

W=$(mktemp -d); mkdir -p $W/j/org/junit $W/out
cat > $W/j/org/junit/Assert.java <<'J'
package org.junit;
public class Assert {
  public static void assertEquals(Object a, Object b){ if(!java.util.Objects.equals(a,b)) throw new AssertionError("expected <"+a+"> but was <"+b+">"); }
  public static void assertTrue(boolean c){ if(!c) throw new AssertionError("expected true"); }
  public static void assertEquals(String m, Object a, Object b){ if(!java.util.Objects.equals(a,b)) throw new AssertionError(m+": expected <"+a+"> but was <"+b+">"); }
  public static void assertTrue(String m, boolean c){ if(!c) throw new AssertionError(m); }
  public static void assertFalse(boolean c){ if(c) throw new AssertionError("expected false"); }
  public static void fail(){ throw new AssertionError("fail"); }
  public static void fail(String m){ throw new AssertionError(m); }
  public static void assertNull(Object o){ if(o!=null) throw new AssertionError("expected null but was <"+o+">"); }
}
J
printf 'package org.junit;\nimport java.lang.annotation.*;\n@Retention(RetentionPolicy.RUNTIME) public @interface Test {}\n' > $W/j/org/junit/Test.java
cat > $W/Runner.kt <<'R'
import org.junit.Test
fun main(a: Array<String>) { var p=0; var f=0
  require(a.toSet().size == a.size) { "duplicate test class on the command line" }
  for (cn in a) { val c = Class.forName(cn); var n = 0
    for (m in c.declaredMethods.filter { it.isAnnotationPresent(Test::class.java) }) { n++
      try { m.invoke(c.getDeclaredConstructor().newInstance()); p++ } catch (e: java.lang.reflect.InvocationTargetException) { f++; println("FAIL ${c.simpleName}.${m.name}: ${e.targetException}") } }
    println("CLASS ${c.simpleName} $n") }
  println("passed=$p failed=$f"); if (f>0) System.exit(1) }
R
cat > $W/Runner.kt <<'R'
import org.junit.Test
fun main(a: Array<String>) { var p=0; var f=0
  require(a.toSet().size == a.size) { "duplicate test class on the command line" }
  for (cn in a) { val c = Class.forName(cn); var n = 0
    for (m in c.declaredMethods.filter { it.isAnnotationPresent(Test::class.java) }) { n++
      try { m.invoke(c.getDeclaredConstructor().newInstance()); p++ } catch (e: java.lang.reflect.InvocationTargetException) { f++; println("FAIL ${c.simpleName}.${m.name}: ${e.targetException}") } }
    println("CLASS ${c.simpleName} $n") }
  println("passed=$p failed=$f"); if (f>0) System.exit(1) }
R

javac -d $W/out $W/j/org/junit/*.java
CP=$(ls $L/kotlin-compiler-embeddable-*.jar $L/kotlin-stdlib-2*.jar $L/kotlin-reflect-*.jar $L/kotlin-script-runtime-*.jar $L/kotlin-daemon-embeddable-*.jar $L/trove4j*.jar $L/annotations-*.jar $COR 2>/dev/null | tr '\n' ':')
M=app/src/main/java/com/aura/ai
T=app/src/test/java/com/aura/ai

# Suites that need OkHttp/MockWebServer (not available to this script). Everything else under app/src/test is compiled and run.
NOT_RUN_FILES="ProviderAdaptersTest.kt AdvancedAdaptersTest.kt"
TESTS=""; for f in $T/*.kt; do case " $NOT_RUN_FILES " in *" $(basename $f) "*) ;; *) TESTS="$TESTS $f";; esac; done

# expected @Test count per class, straight from the sources
awk 'FNR==1{c=""} /^(internal |private )?class [A-Za-z0-9_]+/{c=$0; sub(/^(internal |private )?class /,"",c); sub(/[^A-Za-z0-9_].*/,"",c)} /@Test/{if(c!="")n[c]++} END{for(k in n) print k, n[k]}' $(for f in $TESTS; do echo $f; done) | sort > $W/expected.txt
CLASSES=$(cut -d' ' -f1 $W/expected.txt | sed 's/^/com.aura.ai./' | tr '\n' ' ')

java -cp "$CP" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -cp "$STD:$COR:$W/out" -d $W/out $W/Runner.kt \
  $M/core/text/BidiText.kt $M/core/text/SpeechLang.kt $M/core/i18n/AppLanguages.kt $M/core/ui/WindowSize.kt $M/core/net/UrlPolicy.kt $M/core/text/SyntaxHighlight.kt $M/core/text/MathParser.kt $M/core/audio/LevelMeter.kt $M/core/video/FramePlan.kt $M/core/ocr/OcrPlan.kt $M/core/text/SpeechText.kt $M/core/json/MiniJson.kt $M/core/doc/DocExtract.kt $M/core/img/ImageMath.kt $M/domain/model/Prompts.kt $M/data/backup/BackupCodec.kt $M/data/remote/CustomRest.kt $M/core/text/Markdown.kt $M/data/remote/SseParser.kt $M/domain/model/Models.kt $M/domain/model/FreePolicy.kt $M/core/error/Errors.kt $M/core/ocr/NativeCall.kt $M/core/io/BoundedCopy.kt $M/core/chat/ConversationTail.kt $M/core/chat/Throttle.kt $M/core/chat/ComposerRules.kt $M/core/chat/StreamOverlay.kt $M/core/net/Links.kt \
  $TESTS
java -cp "$W/out:$STD:$COR" RunnerKt $CLASSES | tee $W/run.txt

# Reconciliation 1: every class ran, with exactly the number of @Test methods found in its source.
grep '^CLASS ' $W/run.txt | awk '{print $2, $3}' | sort > $W/actual.txt
if ! diff -u $W/expected.txt $W/actual.txt >&2; then echo "ERROR: executed test classes/counts differ from the sources (diff above)." >&2; exit 3; fi
RUN=$(awk '{s+=$2} END{print s+0}' $W/actual.txt)
# Reconciliation 2: suites deliberately not run, counted from their sources.
NOT_RUN=0; for f in $NOT_RUN_FILES; do NOT_RUN=$((NOT_RUN + $(grep -c "@Test" $T/$f))); done
TOTAL=$(cat $T/*.kt | grep -c "@Test")
echo "reconcile: total=$TOTAL executed=$RUN not_run(needs OkHttp/MockWebServer)=$NOT_RUN"
[ "$((RUN + NOT_RUN))" -eq "$TOTAL" ] || { echo "ERROR: executed + not-run != total" >&2; exit 4; }
PASSED=$(grep -o 'passed=[0-9]*' $W/run.txt | cut -d= -f2)
[ "$PASSED" -eq "$RUN" ] || { echo "ERROR: passed ($PASSED) != executed ($RUN)" >&2; exit 5; }
echo "OK: $RUN executed and passed, $NOT_RUN not executed, $TOTAL total"
