# NeoModeration Privacy & Data Flow

This page lists what NeoModeration keeps on your server and what it sends when
cloud checks are on. Run `/nmod privacy` in-game for a live summary of the
active configuration.

## Local moderation, by default

With no API key and no Discord webhook configured, **no chat or map content
leaves your server**:

- Word, link, server-ad and spam rules run entirely in-process.
- No accounts, no telemetry about chat content, and no network calls for moderation.

## What stays on your server

- Each detection is saved as a case in `plugins/NeoModeration/cases.db`, with
  the player, where it happened, the rule and what was done. The message itself
  is kept only when `moderation.cases.storeContent` is `true` (off by default),
  as a short preview. For a flagged map found in an item frame, the case keeps
  the map's number and position.
- Mutes are saved in `plugins/NeoModeration/mutes.yml` as the player's UUID and
  when the mute ends. Strikes live in memory and reset on a restart.
- With `joinNotice` on and `everyJoin` off, `plugins/NeoModeration/join-notices.yml`
  keeps each player's UUID and when they last saw the notice, until it is due
  again (`intervalDays`). With `everyJoin` on, or the notice off, nothing about a player is kept, and the
  file an earlier setting wrote is deleted at the next start or reload.

## What the cloud receives (only when you add an API key)

When you start free cloud checks (`/nmod trial start`) or add a key
(`/nmod setup <apiKey>`), each checked chat message (or scanned map image) is
sent over HTTPS to the configured endpoint (default
`https://api.neomechanical.com/v1/events`). The request contains:

| Field | Content |
|---|---|
| `actor.externalId` | The player's Minecraft UUID; for a map already hanging in an item frame, the frame's ID instead, so the player who clicked it is not named |
| `actor.username` / `displayName` | The player's name; `item_frame` for a map already hanging in a frame |
| `content.text` | The chat message being checked |
| `content.attachments` | For map-art scans only: the rendered map image |
| `metadata.platformPolicy.thresholds` | Your per-category thresholds |
| `context` | `scopeType: minecraft_server`, tag `chat` |

Messages already flagged by your local rules are **not** sent to the cloud;
local rules run first.

## Retention and training

Every request explicitly sets:

- `persistence: "no_store"`: the platform does not retain the content.
- `learning: { enabled: false, mode: "off" }`: content is never used for model training.
- `includeAnalysisDetails: false`: no extended analysis payloads are returned or kept.

## Timeouts and failure policy

Chat is never delayed more than **2.5 seconds** waiting for the cloud,
regardless of configuration. If the cloud is unreachable the configured
`moderation.chat.failOpen` policy decides whether chat passes (default) or
blocks, and a circuit breaker pauses cloud calls for 60 seconds after repeated
errors; local rules keep running throughout.

## Staff alerts and Discord

Alerts shown to staff (`neomoderation.notify`) include a short preview of the
flagged message. Set `moderation.alerts.includeMessage: false` to keep message
text out of staff chat while keeping the alerts.

If you set a Discord webhook (`/nmod discord <webhook URL>`), the same alerts
go to that Discord channel. Each one holds the player's name, where it
happened, the rule, what was done and, unless `includeMessage` is `false`, a
short preview of the message. Nothing goes to Discord until you set a webhook;
`/nmod discord off` stops it.

## Starting free cloud checks

`/nmod trial start` sends Neomechanical a random install ID, the server
software and version, and the date of the terms you accepted on its start screen.
The ID is kept in `plugins/NeoModeration/.install-id`, so each server gets one
free plan or trial. `/nmod trial status` and `/nmod trial free` (which moves a
running trial to the free plan) send the key and the same install ID, so a free
plan's sign-up link goes only to its own server. None of these carries anything
about players.

The plugin also keeps the date it was first installed in
`plugins/NeoModeration/.first-start` (or `unknown` on a server that upgraded
from before 1.8.0). It stays on your server; only its age bucket goes to bStats.

## Update check

Once at startup NeoModeration asks GitHub's public API for the latest release
(`api.github.com/repos/Neomechanical/NeoModeration/releases/latest`). Like every
request the plugin makes, it names the plugin version and server software in its
User-Agent; it carries nothing about your players. Turn it off with
`updateCheck: false` in `config.yml`.

## Plugin usage metrics

NeoModeration uses [bStats](https://bstats.org/plugin/bukkit/NeoModeration/32542)
with standard technical metrics and 23 plugin-specific aggregate charts. These
report local/cloud modes, cloud health, the cloud plan (none, trial, free plan
or account), which free plan offers an admin was shown, why a start of cloud
checks was refused, how long ago the plugin was installed (in wide buckets),
configuration state, platform family,
detection count buckets, chat detections per thousand messages, chat messages a
day (in wide buckets), how many words are allowed, the share of online players
whose game language is neither the server's nor English, and whether those
languages are trusted. Each is a bucket for the whole server: they include no
message text, individual detections or player names.
Its standard technical payload includes
the online player count; server software/version; plugin version; Java version;
operating-system type; CPU architecture; country; and a pseudonymous server
identifier used for deduplication and anti-abuse. It never includes player
names, chat content, commands, world data, or your Neomechanical API key.

Like any web request, bStats receives the source IP address. Its current
[privacy policy](https://bstats.org/privacy-policy) says that IP addresses are
held for rate limiting for up to 60 minutes and then discarded; aggregated
technical metrics may be retained. Disable all bStats reporting in
`plugins/bStats/config.yml`.
