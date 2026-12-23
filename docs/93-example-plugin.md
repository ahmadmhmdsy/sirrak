# 93 — One complete plugin example

This page is a full, copyable example of adding a feature to Sirrak: a small **Notes** plugin that adds a
Settings row and page, puts a one-line strip above the chat composer, and carries its own Arabic and English
copy. It follows the same shape as the shipped plugins `feature/lab` (destination + pages + run ownership)
and `feature/privacy` (Settings door + page + list slot). The example is a teaching template: the `feature/notes`
module is **not** committed in this repository, so the commands at the end have not been run against it.
`feature/lab` is the compiled reference for the same patterns.

Read [docs/05-architecture.md](05-architecture.md) first for the composition model: a plugin receives services
from `AppContext`, contributes destinations/pages/doors/slots, and never imports another feature. Read
[CONTRIBUTING.md](../CONTRIBUTING.md#adding-a-feature-or-plugin) for the rules summarised here.

## What you will create

```text
settings.gradle.kts                                      + include(":feature:notes")
app/build.gradle.kts                                     + implementation(project(":feature:notes"))
app/src/main/java/app/sirrak/AppComposition.kt           + NotesPlugin(),
feature/notes/build.gradle.kts
feature/notes/src/main/java/app/sirrak/feature/notes/NotesPlugin.kt
feature/notes/src/main/res/values/strings.xml            (Arabic, default)
feature/notes/src/main/res/values-en/strings.xml         (English)
feature/notes/src/test/java/app/sirrak/feature/notes/NotesPolicyTest.kt   (optional, for real state)
```

No `AndroidManifest.xml` is needed for a library module that adds no permission, service, activity or
provider (as `feature/lab` shows). If your plugin needs one, declare only what it uses; never add a network
permission for a feature — network access belongs to the host's declared endpoints and policy.

## 1. Module build file

`feature/notes/build.gradle.kts`, modelled on `feature/lab/build.gradle.kts`:

```kotlin
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "app.sirrak.feature.notes"
    compileSdk = 36

    defaultConfig {
        minSdk = 28
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(project(":core:runtime"))
    implementation(project(":core:design"))

    implementation(libs.androidx.core.ktx)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.lifecycle.runtime.compose)

    testImplementation(libs.junit)
}
```

A feature may depend on `:core:runtime`, `:core:design` and pure-JVM core modules that own the policy it
needs. It must not depend on `:app` or on another `:feature:*`. If your feature needs a policy or a store,
put the interface/record in a pure-JVM core (or `:core:runtime` if it is a cross-feature contract) and let
`:app` bind the implementation — that is how `feature:lab` sees `LabOcrService` without naming the OCR
engine.

## 2. The plugin

`feature/notes/src/main/java/app/sirrak/feature/notes/NotesPlugin.kt`:

```kotlin
package app.sirrak.feature.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.sirrak.core.design.SettingsPageScaffold
import app.sirrak.core.runtime.AppNavigator
import app.sirrak.core.runtime.PageContribution
import app.sirrak.core.runtime.Plugin
import app.sirrak.core.runtime.PluginScope
import app.sirrak.core.runtime.SettingsDoor
import app.sirrak.core.runtime.Slots

/** Stable page id owned by this feature; never localised and never reused for another screen. */
internal const val NOTES_PAGE = "notes.page"

/**
 * Notes example plugin: one Settings door + page and one row above the chat composer.
 * The counter is in-memory on purpose so the example stays self-contained; a real feature keeps
 * state in a host-provided store service behind a contract (see feature/lab and feature/privacy).
 */
class NotesPlugin : Plugin {
    override val id: String = "notes"

    override val requires: List<Class<*>> = listOf(AppNavigator::class.java)

    override fun install(scope: PluginScope) {
        val navigator = scope.service(AppNavigator::class.java)
        var count by mutableStateOf(0)

        scope.door(
            SettingsDoor(
                id = "notes",
                labelRes = R.string.notes_door_title,
                order = 70,
                // Live summary: recomposed whenever the Settings root recomposes (e.g. after a page pop).
                summary = { stringResource(R.string.notes_door_summary, count) },
                onClick = { navigator.push(NOTES_PAGE) },
            ),
        )

        scope.page(
            PageContribution(NOTES_PAGE, labelRes = R.string.notes_door_title) {
                SettingsPageScaffold(
                    title = stringResource(R.string.notes_door_title),
                    onBack = { navigator.back() },
                ) {
                    NotesCard(count = count, onAdd = { count++ })
                }
            },
        )

        // ChatTopBarTrailing, ChatComposerTrailing, ChatComposerAbove, ChatAnswerActions are declared
        // by feature:chat; SettingsSections by feature:settings. Registering into an undeclared or
        // wrongly-typed slot fails at composition.
        scope.slotList(Slots.ChatComposerAbove, order = 50) {
            NotesStrip(count = count, onAdd = { count++ })
        }
    }
}

@Composable
private fun NotesCard(count: Int, onAdd: () -> Unit) {
    OutlinedCard(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (count == 0) stringResource(R.string.notes_empty) else stringResource(R.string.notes_count, count),
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(onClick = onAdd) { Text(stringResource(R.string.notes_add)) }
        }
    }
}

@Composable
private fun NotesStrip(count: Int, onAdd: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.notes_strip, count),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(onClick = onAdd) { Text(stringResource(R.string.notes_add)) }
    }
}
```

Notes on what this shows and what a real plugin changes:

- **Services by contract.** `requires` names the interfaces; `scope.service(...)` returns the one host
  instance. `AppNavigator` is the only one needed here. The host's navigation registry decides what
  `push`/`back` do; never construct a navigator or an Activity inside a feature.
- **State.** Snapshot state created in `install` outlives recomposition and page pops for the process
  lifetime. Real user data belongs in a host-provided store (JSON written through `AtomicFiles`, as in
  `FileLabDraftStore`), with a contract the feature consumes; provide the store in `:app` and let the
  plugin own only the record and serialisation.
- **No hardcoded user-visible text.** Every visible string is a resource in both locales; no hex colours
  (use the role from the applied theme pack) and no raw dp values outside layout spacing.
- **Disposal.** If you create a scope, register its cancellation with `scope.effect { ... }`; the container
  runs effects last-in-first-out on `AppContext.close()`.
- **Slots.** `slotList` contributes an ordered item to a list slot owned and rendered by another module.
  Use `slotSingle` only for a slot declared `Single`. Read the owner's slot declaration in
  `core/runtime/.../Slots.kt` before registering.

## 3. Copy in both languages

`feature/notes/src/main/res/values/strings.xml` (Arabic is the default):

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="notes_door_title">ملاحظاتي</string>
    <string name="notes_door_summary">%1$d ملاحظة في هذه الجلسة</string>
    <string name="notes_empty">لا ملاحظات بعد.</string>
    <string name="notes_count">%1$d ملاحظة</string>
    <string name="notes_strip">ملاحظات: %1$d</string>
    <string name="notes_add">أضف ملاحظة</string>
</resources>
```

`feature/notes/src/main/res/values-en/strings.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="notes_door_title">My notes</string>
    <string name="notes_door_summary">%1$d notes in this session</string>
    <string name="notes_empty">No notes yet.</string>
    <string name="notes_count">%1$d notes</string>
    <string name="notes_strip">Notes: %1$d</string>
    <string name="notes_add">Add note</string>
</resources>
```

Both files must declare exactly the same names; `scripts/check-copy.ps1` fails otherwise and also rejects
unused resources and absolute network/privacy claims. Plurals belong in `<plurals>` if the count needs
Arabic plural forms rather than a single `%1$d` string.

## 4. Wire it in

Three lines register the module and the plugin:

```kotlin
// settings.gradle.kts
include(":feature:notes")

// app/build.gradle.kts -> dependencies { ... }
implementation(project(":feature:notes"))

// app/src/main/java/app/sirrak/AppComposition.kt -> the manifest list in AppComposition.build
NotesPlugin(),
```

The manifest list is the one place that names plugins. `features.order` and `features.enabled` in
`app/src/main/assets/config/app.json` can reorder or disable ids without code changes, but they cannot add
a plugin that is not in the manifest; an id in the config with no manifest entry is logged and ignored.
Adding a new plugin needs no new page id in `PageIds` if the id is owned by the feature (as
`NOTES_PAGE` is); add an id to `PageIds` only when another module must open the page. Add a destination
(`scope.destination(Destination(id, labelRes, icon, order, content)))`) only if the feature deserves a
bottom-navigation tab — the four shipped tabs are Chat, Library, Lab and Settings and adding a fifth is a
product decision, not a plugin detail.

If the plugin introduces a new cross-feature service, add its interface to
`core/runtime/src/main/java/app/sirrak/core/runtime/Contracts.kt` (or a new contract file in `:core:runtime`),
provide the implementation in `:app` with `context.provideService(...)` (or from your plugin with
`scope.provide(...)`), and list the interface in `requires` of every plugin that consumes it. Installation
order follows `requires`; a missing provider or a cycle fails composition with the missing types named.

## 5. Tests and commands

What to run after adding the module:

```powershell
# the manifest resolver and composition contracts (the JVM suite that covers the manifest list)
.\gradlew :app:testLibreDebugUnitTest --tests "app.sirrak.AppCompositionTest"

# your own JVM policy tests, if you add state/logic (keep semantics in a pure-JVM module or a plain class)
.\gradlew :feature:notes:testDebugUnitTest

# compile the plugin into the debug APK and run the copy lint (AR/EN parity, unused strings)
.\gradlew :app:assembleLibreDebug
pwsh -File scripts/check-copy.ps1
```

If the plugin renders UI that must be verified, add an instrumentation test under
`app/src/androidTest` and follow [docs/91-emulator-and-device-testing.md](91-emulator-and-device-testing.md);
a JVM screen test without a device is not device evidence. Do not run the full `:app:testLibreDebugUnitTest`
suite casually while other work is in the tree — targeted `--tests` runs are the fast loop, and the full
suite is the pre-merge gate (see CONTRIBUTING.md).

## 6. Checklist

- [ ] Module builds with `:core:runtime` + `:core:design` only; no feature-to-feature or feature-to-app dependency.
- [ ] `requires` lists every service the plugin reads; the host provides each one.
- [ ] Plugin id is unique and lowercase; the manifest line is the only `AppComposition` edit.
- [ ] Page/destination/slot/door ids are stable, non-localised and checked against the owner's declarations.
- [ ] Every user-visible string is in `values/` and `values-en/`; `check-copy.ps1` passes.
- [ ] Any scope or listener has a `scope.effect` teardown.
- [ ] Tests cover the state/policy, not just that the plugin installs.
- [ ] `CONTRIBUTING.md`, this page and `docs/README.md` stay true if the recipe changes.
