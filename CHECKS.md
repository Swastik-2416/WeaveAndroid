# Android 0.4 verification

Run `./gradlew testDebugUnitTest assembleDebug` from this folder. The 0.4 debug build passed five discussion tests and four community tests.

## Emulator checks

The API 37 emulator installed the debug APK over the prior version. Guest browsing used the configured staging backend. Signed-in write checks used a separate application ID and an in-memory backend.

| Screen | Result |
| --- | --- |
| Buzz | One ranked feed with a compose action. No feed selector. |
| Post | Verified elbow connectors on a four-level sample discussion. |
| New post | A text post returned to the top of the feed. Android photo selection, local draft restoration and photo submission reached the in-memory backend. |
| Community | Verified cover clipping, group metadata, member counts and navigation from Explore to About. |
| Group | Verified Open, Resolved and a question with three responses, including a nested reply. |
| New Community | A sample group created its admin membership and appeared under Following. |

## Remaining integration checks

Use a staging account to verify login continuation, storage upload and image retrieval on another device, membership permissions, posting, voting, accepted answers and private group visibility. Confirm recovery if the backend accepts a new group but rejects the admin membership. No real posts or groups were submitted during this verification.
