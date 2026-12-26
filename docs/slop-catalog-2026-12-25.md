# Slop catalog: the junk that LLMs add to code

Use this list when you read a file of this repo. Give each finding a key from it, for example `SLOP-DUP`.

**The one test.** Name what breaks when the code is gone: a user, a stored file, an old Android version, a
library contract, a test double, a real bug. If you can name nothing, and a search of the whole repo agrees,
it is junk. If you are not sure, report it as "unsure". Do not delete it.

**How the examples were chosen.** Each one is public code that I opened. "LLM link" says how we know that a
model had a part in it:

- **shown**: the commit that first added the code, on any branch or pull request, names a coding agent, as
  author or co-author.
- **not shown**: a cleanup called the code slop or dead, or fixed it as a bug, but the commit that first added
  it names no agent.

A kind whose example has no shown link is here because the pattern is real. That example does not prove that
LLMs add it.

Code people wrote can hold the same junk, so judge the code, never its author.

---

# 1. The kinds, each with a published example

## Tests

### SLOP-NOFAIL: a test that cannot fail
No change to the app can turn it red: it has no assertion, compares a value with itself, or checks a local
that it has just set.

```kotlin
assertEquals("Second band color should be Mustard", Mustard.value, Mustard.value)
```
[liftoff `StripesTest.kt`](https://github.com/corporealshift/liftoff/commit/5d2b82c91a13618822f47c3325919c7af8f2a8fb),
replaced in [PR 84](https://github.com/corporealshift/liftoff/pull/84). LLM link: not shown. That squash commit
names Claude, but the [branch commit](https://github.com/corporealshift/liftoff/commit/7b8f5cf94a303eb8a90ac124fb8646cac182fc12)
that wrote the line names no agent. The weak cousin checks only that a value exists. In a
[study of eight agent-assisted repos](https://arxiv.org/html/2612.22284), 15–30% of the Python tests were
weak in this way.

### SLOP-FAKE: a test of its own fake or mock
The behaviour that it checks lives in the test double, so no app code runs.

```kotlin
class ChatRepositoryTest { private lateinit var chatRepository: FakeChatRepository
```
[enclave PR 67](https://github.com/shippopotamuslabs/enclave/pull/67) deleted it: "no production
ChatRepository implementation was ever exercised". LLM link: not shown
([first commit](https://github.com/shippopotamuslabs/enclave/commit/c2c3bdfdfca5f0474e54006b55ae9d79e662e7b9)).

### SLOP-TYPES: a test that repeats what the types prove
It checks an enum name, a constructor argument or a data-class getter against the text of its declaration.

```kotlin
assertEquals("VISION", ModelType.VISION.name)   // and 13 more like it
```
[enclave PR 67](https://github.com/shippopotamuslabs/enclave/pull/67), `ModelTypeTest`. LLM link: not
shown ([first commit](https://github.com/shippopotamuslabs/enclave/commit/2b8d58d54e7931aaebe6643e51afa873e75d237d)).

### SLOP-FRAMEWORK: a test of the language, library or framework
It would only fail if Kotlin, Room, Compose or Hilt were broken.

```kotlin
assertEquals(offline, offline.copy(profileImageURL = offline.profileImageURL))
```
[ThystTV PR 207](https://github.com/tzii/ThystTV/pull/207): "exercising only Kotlin compiler-generated
`data class copy/equals`". LLM link: not shown
([first commit](https://github.com/tzii/ThystTV/commit/978da48e4566a459afda6e6efd561c9b99ad717d)).
An example with a shown link (Claude), in TypeScript: [beevibe](https://github.com/beevibe-ai/beevibe/commit/6e030c0da1da5e116affb4289fa413519aeb6fa7)
builds the same key twice and asserts `toEqual`; [PR 516](https://github.com/beevibe-ai/beevibe/pull/516) proposed to
remove it.

### SLOP-GONE: a test that a removed feature is gone
It only fails if somebody types the old name again.

```ruby
it "no longer renders notifications inside the profile page body" do
```
[citysocial](https://github.com/danecjensen/citysocial/commit/b99428161423790c5a49d4482e88f971ec48c0ec),
removed in [PR 59](https://github.com/danecjensen/citysocial/pull/59): "It only fails if someone re-adds that
exact subtitle string." LLM link: shown (Claude).

### SLOP-PIN: a test that repeats a constant
It copies a literal from the source. A wanted change breaks it, and the only fix is to type the new value.

```ts
it("DEFAULT_TASK_CAP is 1", () => { expect(DEFAULT_TASK_CAP).toBe(1); });
```
[beevibe](https://github.com/beevibe-ai/beevibe/commit/561c4eecf75fe5890c6743593961130a5598b7ed);
[PR 516](https://github.com/beevibe-ai/beevibe/pull/516) proposed to remove it. LLM link: shown (Claude).

### SLOP-GREP: a test that reads the source text
It searches a source file for a string. A rename breaks it; a real bug does not.

```python
assert '"own_suggestion"' not in inspect.getsource(xo.create_children)
```
[flora-validation](https://github.com/forrtproject/flora-validation/commit/fceed20eaee6c38411ab9972af90353312685136);
[PR 40](https://github.com/forrtproject/flora-validation/pull/40) proposed to remove "brittle source-grep
tests". LLM link: shown (Claude).

## Code

### SLOP-WRAP: a wrapper that does nothing
A function or class that only passes its arguments on, or only renames.

```ts
export function brightspaceOf(connections) { return connectionOf(connections, "brightspace"); }
```
[hayzen](https://github.com/omaribrahim6/hayzen/commit/86bb1c468e0608cb22e18f93c29770ac31b0ee9e) (types
left out here), removed in [PR 124](https://github.com/omaribrahim6/hayzen/pull/124). LLM link: shown (Claude).

### SLOP-ABSTRACT: abstraction that nobody needs yet
An interface, factory, layer or generic type with one use, built for a future that is not planned.

```ts
/** English-only stand-in for the `gt-react` API … real translations can drop in later. */
export function m(message: string): string { return message; }
```
[hayzen `i18n.tsx`](https://github.com/omaribrahim6/hayzen/commit/40be68431fb113ac47009ac3eaf5b4d69baeb3fb):
a translation layer that translates nothing, removed in
[PR 124](https://github.com/omaribrahim6/hayzen/pull/124). LLM link: shown (Claude).

### SLOP-COMMENT: a comment that repeats the code
The next line or the name already says it.

```js
// Time constants
TIME: {
```
[classroom-widgets `constants.js`](https://github.com/tinkertanker/classroom-widgets/commit/5171b96548dd88d48681792b171eab46d3abe37a),
removed in [PR 323](https://github.com/tinkertanker/classroom-widgets/pull/323). LLM link: shown (Claude).

### SLOP-HISTORY: a comment that tells the story of the work
It describes a past edit, a task or a chat, not the code as it is now. Git keeps that story.

```js
MAX_QUESTION_LENGTH: 500,           // Reduced from 1000 for better UX
```
The same file, [a later commit](https://github.com/tinkertanker/classroom-widgets/commit/278ceffa49f7fa1bdad1eace7cc9871ce93073af),
removed in the same PR. LLM link: shown (Claude). Users also report comments that make
"references to the chat with Claude itself"
([claude-code issue 65961](https://github.com/anthropics/claude-code/issues/65961)).

### SLOP-LEGACY: support for an old thing that nobody has
Shims, aliases, fallbacks or old readers for a version, format or caller that does not exist.

```swift
// Decode-only compatibility for receipts persisted before per-component session hashing.
let legacySession: String?
```
[neonink PR 182](https://github.com/pandemicsyn/neonink/pull/182) removed it: git history showed it
"to have never been written by any shipped build". LLM link: not shown
([first commit](https://github.com/pandemicsyn/neonink/commit/6585d06101e92440fb32e8f7649b30a64ad47890)). In Kotlin,
[async_wallpaper PR 65](https://github.com/codenameakshay/async_wallpaper/pull/65) removed "pre-Android 7
code that can never run with `minSdk 24`". LLM link: not shown
([first commit](https://github.com/codenameakshay/async_wallpaper/commit/bc6eed032ab07fc5b57282caad8ee65b4580352f)).

### SLOP-IMPOSSIBLE: handling for a case that cannot happen
A null check, branch, default or `catch` for a state that the types, the caller or an earlier check rule out.

```ts
if (started || typeof document === "undefined") return;
```
[hayzen `themeEffects.ts`](https://github.com/omaribrahim6/hayzen/commit/8dd250099ca7fb32aeb0e479bd1bde380473b081):
[PR 124](https://github.com/omaribrahim6/hayzen/pull/124) removed it as one of the "browser-only SSR guards".
LLM link: shown (Claude).

### SLOP-SWALLOW: an error that disappears
A failure becomes an empty value, a default or silence, and nobody can see it.

```ts
} catch {
  // The folder stays; the next end of the task asks again.
}
```
[magnet](https://github.com/SCD-24/magnet/commit/40f393c84acb74c71f0e14b239de43f6d34a7f4f); later an empty
`catch {}`, until [PR 280](https://github.com/SCD-24/magnet/pull/280) logged the failure. LLM link: shown
(Claude). Two Kotlin forms, LLM link not shown:

- **A silent unsafe fallback.** When encryption failed, the credential was stored as plain Base64:
  `catch (_: Throwable) { PREFIX_PLAIN + Base64.encodeToString(…) }`
  ([first commit](https://github.com/Lucosec/sintonia-iptv/commit/7bce45bb35221d29b859c006fc52f8cdc5e6f028), removed in
  [PR 1](https://github.com/Lucosec/sintonia-iptv/pull/1)).
- **A swallowed cancellation.** `return runCatching { client.request(httpRequest) }` turns a cancelled
  coroutine into a failed request
  ([first commit](https://github.com/PaleBlueApps/pale-blue-kmp-core/commit/4667b5a588b42093c601991f80bbf417eba5712e);
  [PR 18](https://github.com/PaleBlueApps/pale-blue-kmp-core/pull/18) proposed a fix).

### SLOP-DUP: the same logic written several times
A second copy of a helper, constant, query, mapping or test setup. The copies often look different but do the
same thing.

```kotlin
MonthDay(date = date, count = count, level = intensityLevel(count, maxCount), isToday = date == today, …)
```
Built twice in one file of PoolTrack; [PR 289](https://github.com/SamiPr0/PoolTrack/pull/289) made one
`monthDay()`, and also joined two copies of `METERS_PER_KM`. LLM link: shown (Claude, in the commits of
the [first](https://github.com/SamiPr0/PoolTrack/commit/d6ae78033513c8cd4f3880e9d02c3f8c4ec59178) and the
[second](https://github.com/SamiPr0/PoolTrack/commit/3ee69459d976ce3cfe55121d55f4f1a9338d9305) copy). In a
[study of agent pull requests](https://arxiv.org/html/2601.21276v1), the redundancy score of agents was 1.87
times that of people. That figure comes from one repo, crewAI, and the study says that it might not
generalize.

### SLOP-DEAD: code that nothing uses
Unreachable or uncalled code, unread fields, unused dependencies and resources, commented-out code, and code
that only its own tests call.

```kotlin
suspend fun recordSwimDuration(entry: Entry, durationMillis: Long)   // "no longer used by the app"
```
Kept in an interface, two repositories and a fake, with tests of its own, until
[PoolTrack PR 289](https://github.com/SamiPr0/PoolTrack/pull/289). LLM link: shown
([Claude](https://github.com/SamiPr0/PoolTrack/commit/02df04c4ad2f4f8868c91d1f379eb8ebc3e342e1)). In Gradle,
[sceneview PR 5608](https://github.com/sceneview/sceneview/pull/5608) removed seven aliases of
`libs.versions.toml` that no build file read. LLM link of three: shown (Claude), for
[`publish-gradlePlugin` and `detekt-gradlePlugin`](https://github.com/sceneview/sceneview/commit/efc8dad8d97c4b2593708b02498f4adf12d3206d)
and for
[`androidx-compose-ui-text-google-fonts`](https://github.com/sceneview/sceneview/commit/390d7fc5da2c1821b9c658aa9e78db8ef3c451e6).
LLM link of the other four: not shown. `androidx-media3-exoplayer`, `androidx-media3-ui`,
`kotlin-gradlePlugin` and `android-gradlePlugin` came with an
[earlier commit](https://github.com/sceneview/sceneview/commit/217e5a7c77c528b5fe76ef348c574fe2601f10d6) that
names no agent.

### SLOP-OPTION: an option that nobody sets
A parameter, flag, input, output or config key that has one value everywhere, or that nobody reads.

```yaml
outputs:
  cache-key:
    value: ${{ steps.identity.outputs.key }}
```
A CI action of
[classroom-widgets](https://github.com/tinkertanker/classroom-widgets/commit/18afbb9aea8d8bbe3a5a15cf65ef0e453cc9f378);
[PR 323](https://github.com/tinkertanker/classroom-widgets/pull/323) removed the "unused composite-action
`outputs:`". LLM link: shown (an Amp agent thread).

## Build, CI and files

### SLOP-GATE: a check that cannot stop anything
The step runs and shows green, whatever it finds. This is the CI form of `SLOP-NOFAIL`.

```yaml
- run: npm test || true
```
[Austrian-law-mcp](https://github.com/nl97/Austrian-law-mcp/commit/f8070c8f5f3193f50f782a13b8ac99c284a3fa03),
in its publish workflow. LLM link: shown (Claude). Also
[groote-ai](https://github.com/rom-orlovich/groote-ai/commit/2bf452de0ba2ae510b9a5659bcc50413803213fa), by
Claude: `continue-on-error: true` on lint, type check and test jobs.

### SLOP-BUILD: a loose or repeated version in a build file
A wildcard version, or a version typed in a module instead of the catalog. The build can change or break
although nobody changed the code.

```kotlin
id("com.codingfeline.buildkonfig") version "+"
```
[recstar](https://github.com/sdercolin/recstar/commit/3d6dbfd7400a52f8cd150e691e3af435d7daf1e7),
pinned in [a later fix](https://github.com/sdercolin/recstar/commit/227e44312ead0b7d0ce8964fcb71c9be2abe5c00):
"+" had come to mean a release that the project's Gradle could not run. LLM link: not shown. Agents do add these: a
[study of build files that agents changed](https://arxiv.org/html/2601.16839v1) counts 97 wildcard versions,
its most common smell.

### SLOP-FILES: a file that nothing reads
A report, copy, log or data file that no build, test or page uses.

```text
deleted: artifacts/tokenizer.json   (6.6 MB)
```
[LexiMind PR 41](https://github.com/OliverPerrin/LexiMind/pull/41): its description calls this "an unread November 2025
tokenizer", part of "9 MB of unused data". The proof is that description and the list of deleted files. LLM
link: not shown ([first commit](https://github.com/OliverPerrin/LexiMind/commit/37769a519ea6c223eab5fac8a782200238aab7c9)).

---

# 2. How to recognise each kind here, and what to keep

"Keep" lists the look-alikes. The file names are places in this repo where the look-alike is real. They are
examples, not a full list.

| Key | Signs in Kotlin, Gradle and CI | Keep: it looks like this but is needed |
|---|---|---|
| SLOP-NOFAIL | No `assert…`, `verify` or `fail`; both sides are the same expression; the expected value is computed with the app's own function; only `assertNotNull`; an assertion in a callback that may never run; Kotlin `assert()` run without `-ea`, where it never throws. Gradle's test task sets `-ea` by default, so there such a test can work. | A test whose point is "does not throw", when its name says so. `assertNotNull` before stronger checks. A screenshot test: the Roborazzi verify task compares it, not an `assert`. |
| SLOP-FAKE | The subject of the test is a `Fake…` or a mock; the mock returns the value that is then asserted. | Fakes used as input to a real ViewModel (`FakeRepository.kt`). A fake at a true edge: network, clock, account. |
| SLOP-TYPES | `X.name == "X"`; build an object, read the same field back; `is` checks that the compiler already did. | Names and shapes that leave the app: Room columns, Firestore fields, JSON keys, saved-state and navigation keys. A test of them guards users' data (`CloudBookmarkMappingTest.kt`). |
| SLOP-FRAMEWORK | Tests of `copy`, `equals`, `StateFlow` or a plain Room insert, with no query or rule of ours. The template test `ExampleInstrumentedTest.kt` is a candidate. | Tests of our SQL, converters, migrations and custom semantics. A test that pins a library behaviour we rely on, with that reason written down. |
| SLOP-GONE | Names with "no longer", "removed", "is gone"; `assertDoesNotExist` on text that no code can show any more. | A negative check of a live rule: the bar hides while selecting, an error is absent on success. A guard against a return that would harm, such as the retired-library gate in `buildscripts/dependency-gate.gradle`. |
| SLOP-PIN | A constant or default compared with the same literal; a copied list of all entries. | A number with an outside reason: contrast ratio, minimum touch size, stored format, server limit. Test the reason where you can. |
| SLOP-GREP | `File("src/…").readText()` in a test, then `contains`. | A rule over the whole code that no type can hold: `ColorGateTest.kt` (no colour literals outside the theme) and `DataLayerContractTest.kt` (no `runBlocking`). Best with a planted failure, which proves that the search finds something: `ColorGateTest.kt` has one, `DataLayerContractTest.kt` has none. |
| SLOP-WRAP | A one-line body with the same arguments; a use case that calls one repository function; a composable that only forwards; a `typealias` with one use. | Hilt `@Provides` and `@Binds`. A wrapper that fixes an argument for many callers, narrows access, or hides an Android type from a test. |
| SLOP-ABSTRACT | An interface with one implementation and no fake; a factory for one class; a sealed type with one case; a generic with one type; a one-use `Manager`, `Helper` or `Handler`. | An interface that tests replace: `RepositoryModule.kt` and `PreviewModule.kt` say so. Room DAOs, Hilt modules and assisted factories, which the tools require. |
| SLOP-COMMENT | KDoc that spells out the name; `@param id the id`; a heading over each block; "Step 1". | Comments that give a reason, a limit, a unit, a trap or a link. KDoc on a rule that the signature cannot show, as in `LinkCheck.kt`. |
| SLOP-HISTORY | "now", "previously", "changed from", "new", "fixed", a task or finding number, "as requested". | A reason that is still true: "an older file has no such column, so…". An upgrade note with a condition, such as the `sdlc-debt` note in `AppStateSync.kt`. |
| SLOP-LEGACY | `legacy`, `old`, `compat`, `V1`; `@Deprecated` with no callers; `SDK_INT` checks at or below `minSdk`, which is 24 here; a flag whose old side is dead. | The Room `AutoMigration`s from version 1 to 4 and the schemas 1 to 4 in `app/schemas`. They show that the database had those versions, not that an installed app still holds an old one. That is a reason to be careful: keep them unless the owner says otherwise. `SDK_INT` checks above 24 (`NightMode.kt`, `IntentActivity.kt`). Readers of data that a shipped build, the cloud or an export wrote. |
| SLOP-IMPOSSIBLE | `?.` or `?:` on a non-null type; an `else` on a complete `when`; the same check in caller and callee; `try` around code that cannot throw; `!= null` just after a non-null return. | Checks where data comes in: shared links, intents, Firestore, files, JSON, web pages, Java types with unknown nullness. Races, process death, a view that is already gone. A `require` that stops a wrong call early. |
| SLOP-SWALLOW | `catch (_: Exception) {}`; `getOrNull()`, `getOrDefault` or `emptyList()` with no log or error state; a broad `catch` in a coroutine that does not rethrow `CancellationException`; a "safe" value after a failed save. | A failure that is a normal answer: a bad URL is `LinkCheck.Invalid`. A logged fallback with a stated reason: `AppStateSync.kt` keeps the defaults for a damaged file. `catch (e: CancellationException) { throw e }` is needed before a broad `catch`; it is not noise. |
| SLOP-DUP | Two functions with the same steps and other names; the same `when`, colour, size or text in several files; the same setup in many tests; the same shell lines in several workflows. Search by what it does, not by its name. | Things that are equal by chance and change for different reasons. Two similar helpers with a wanted difference. Short repeats in tests that make each one readable. |
| SLOP-DEAD | No reference in main; only tests call it; commented-out code, as in `StorageServiceImpl.kt` and `worker.kt`; an unused dependency, catalog alias, string or drawable. | Code reached without a Kotlin call: manifest classes, WorkManager workers, Hilt bindings, serializers, `@Preview`, R8 keep rules, tasks that CI or a person runs, runtime-only dependencies such as the profile installer. Search XML, Gradle, YAML and `proguard-rules.pro` too. |
| SLOP-OPTION | A parameter that every caller leaves at its default, or always gives the same value; a build flag or workflow input that nothing reads. | `modifier: Modifier = Modifier` on a shared composable. Injected clocks and dispatchers that tests set. Inputs that a person sets by hand (`manual-release.yml`, `-PdependencyGateSeed`). |
| SLOP-GATE | `\|\| true` or `continue-on-error: true` on a test, lint or build step; `ignoreFailures = true`; a lint baseline that only grows; `@Ignore` with no reason; a job that only echoes. | A step whose result a later step checks: the build step of `pr_check.yml` goes on so that it can comment, then "Fail job if build failed" fails the job. `if: always()` on uploads and reports. A gate that is off for a written reason with an end: judge if the reason still holds (`android_build.yml`, ktlint and detekt). |
| SLOP-BUILD | `+` or `latest.release` as a version; a version typed in a module instead of the catalog; the same block in two modules. | A version that is held back, or a `force`, with the reason beside it. |
| SLOP-FILES | Reports, logs, plans, copies or screenshots that no build, test or page uses. | Room schemas, screenshot goldens, licences, the baseline profile, records under `.ai/`. |

---

# 3. Rules for the reader

These are recommendations.

1. **Prove it before you report it.** Give the key, `file:line`, what it does, and the search that found no
   need for it. "Looks generated" is not proof.
2. **For a test, name the change to the app that it should catch.** Break that code: if the test stays green,
   it proves nothing. If another test goes red too, name the one to keep. The
   [test table of oh-my-openagent](https://raw.githubusercontent.com/code-yeongyu/oh-my-openagent/dev/packages/shared-skills/skills/programming/references/testing/junk-classes.md)
   uses the same proof.
3. **Mend before you delete.** A weak test of a real rule needs a better assertion. A swallowed error needs a
   log, an error state or a rethrow.
4. **Do not make new slop.** Do not add a test that the old code is gone, a comment that says what you
   removed, or an alias for the old name.
5. **Stop at billing, sign-in, migrations and data deletion.** Report those. The owner decides (D-005).
6. **One finding, one key.** When two fit, take the one that names the fix: dead old support is `SLOP-LEGACY`,
   other unused code is `SLOP-DEAD`.
