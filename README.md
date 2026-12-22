# Weave for Android

Open this folder in Android Studio. The native Kotlin and Jetpack Compose app targets API 37 and supports API 26+. The project includes the Gradle 9.6 wrapper. Use the Android Studio bundled JDK and install SDK platform 37 and build tools 36.0.0.

Run `./gradlew assembleDebug` to build or `./gradlew installDebug` with an emulator connected. The debug APK is under `app/build/outputs/apk/debug/`.

## Local setup

Home, Search and the Folk Library work offline. The app includes a snapshot of 92 English stories from the Weave cultural library seed and 54 illustrations. Stories without matching artwork use a landscape drawn in Compose. Bookmarks, read status and text size are local to this installation.

Guests can browse public Buzz posts, comments, communities, and upcoming events. Buzz uses the server ranking with local diversity and repost filtering. The current feed loads up to 300 recent posts.

For connected development add these properties to the ignored local.properties alongside sdk.dir.

```properties
SUPABASE_HOST=your-staging-project.supabase.co
SUPABASE_PUBLISHABLE_KEY=your-staging-publishable-key
```

Use a publishable key only. These values are compiled into the app. Sign in with an existing staging account. Sessions live in memory and require another login after expiry or process restart. No iOS checkout or backend migration is required.

## Scope

This is a development build. Connected screens use Supabase Auth and REST for recent Buzz posts and interactions, community membership and Q&A, upcoming events, profile and existing text conversations. Refresh manually to see changes. Search filters the locally loaded data.

The connected workflows still need staging validation. Before release, finish account registration and recovery, Android device verification, session renewal, account and moderation controls, realtime updates, video attachments, live Pods, event creation, community invitations and admin tools, full calendar, localization, and the remaining iOS flows. Do not use this build with production data.

## Buzz 0.4

Swipe down to refresh Buzz. Open a post to read discussions. Tap a comment bubble to collapse it, or choose Reply to address that comment. After three levels of indentation, Read more opens the next branch in Thread. The bar in Thread replies to the branch root unless you select a different comment. Sending requires an account. Comment likes are local to the screen. Photo and text drafts are saved on this device per account.

Run `./gradlew testDebugUnitTest` for discussion ordering, depth, collapse and missing-parent tests. The previews named reply-test and thread-test show an isolated test conversation.

## Community 0.4

Explore shows communities the viewer has not joined. Open a card to read the description and rules, see participants, or browse the group. Following opens joined groups directly. Open and Resolved support question search, tag filtering and sorting. The Events section shows upcoming group events. Pods lists active rooms for signed-in users. Voice and room controls are pending.

New Community supports a cover photo, categories, region, visibility and rules. Creating a group and assigning the administrator are separate backend writes. Validate both on staging before rollout. The Android form saves categories directly on the group. Separate tag mappings, custom tiers and invitations remain future work.

Run `./gradlew testDebugUnitTest assembleDebug` to verify the debug build. The community tests cover relevance, query filters, reply grouping and creation payloads.
