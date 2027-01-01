# NeoModeration

NeoModeration by Neomechanical is a free chat filter for Minecraft servers. It stops swearing, slurs, server ads, scam links and spam from the first start, with no account and no other plugin. A blocked message is not sent, the player is told why, staff get an alert and it is kept as a case. Nobody is muted, kicked or banned until you set that up.

Optional AI checks also read what a message means and look at map art. They are free up to 2,000 chat messages and 2,160 map pictures a day, with no account and no end date.

[About 95 servers run it](https://bstats.org/plugin/bukkit/NeoModeration/32542), as counted by bStats.

## Setup

1. Put `NeoModeration-1.9.1.jar` in `plugins/` and restart. It needs Java 17 or newer.
2. Type a swear word in chat. It is stopped and you are told why.
3. Run `/nmod allow url add play.yourserver.net` so players can share your own address.

If your rank has the `*` permission, you skip the filter: test with `/nmod test <message>` or from a normal player's account. `/nmod test` tries any message without sending it, and never punishes anyone. It does not count messages, so spam limits need real chat.

Good to know:

- `/nmod mode monitor` tells staff without blocking anything. `/nmod mode enforce` blocks again.
- `/nmod surface chat censor` shows `****` in place of a bad word and lets the rest of the message through. Players can still read the original by pointing at the mark beside the line; blocking hides it. `/nmod surface chat block` holds the whole message back again.
- Discord invites pass until you run `/nmod url add discord.gg`. Then let your own through with `/nmod allow url add discord.gg/yours`. An invite written as `discord.com/invite` needs its own line: `/nmod url add discord.com/invite`.
- `/nmod doctor` lists every setting that needs attention.

## AI checks

A word list cannot read meaning. Harassment and threats in plain words, encouragement to self-harm, scams with no banned word and abuse in other languages all pass one. The Neomechanical Moderation API's AI models read each message in eight categories: sexual content, hate, harassment, violence, scams, spam, illicit activity and self-harm.

1. `/nmod ai` says what the checks send, how their decisions work and which terms starting accepts. `/nmod ai start` turns them on.
2. At first they only alert staff, so you can see what they would stop. When you trust them, run `/nmod cloudmode enforce`.
3. `/nmod ai status` shows today's checks. When they are used up, the word lists carry on alone until 00:00 UTC (or, with `moderation.chat.failOpen: false`, chat waits for the checks). Each player can use at most a quarter of the day's checks.

To check more than that, run `/nmod ai status` in game and press [Keep cloud moderation]. It puts the plan in a free account, keeps your free checks, and lets you pay for the ones past them.

If you already have a Neomechanical account, connect its key with `/nmod setup YOUR_KEY`. That key takes the place of the free checks a server has, so a server with free checks is asked to confirm it first: `/nmod setup YOUR_KEY confirm`. `/nmod doctor` checks the key, the connection and your credits, and links to the [billing page](https://neomechanical.com/billing?src=neomoderation_credits) if they run out. [NeoModeration on our site](https://neomechanical.com/neomoderation?src=neomoderation_github).

## What runs without a key

- Starter lists of swear words and slurs in English, plus the Spanish, French, German, Portuguese or Turkish list that matches `locale` in `config.yml`. `moderation.offline.languagePacks` takes `[auto, es]`, `[all]` or `[]`. A word only matches from the start of a word to the end of one, so "assignment" and "Scunthorpe" stay clean. Matching sees through spacing and punctuation ("f uck", "f'uck", "k y s"), accents, look-alike letters, leetspeak and words split across rapid short messages. Everyday words that together spell a listed word stay clean, as in "put a torch here". That counts English and the server's language for every list, and, when the server trusts players' game languages, the player's own language for the language packs. Write a word with a space, such as "ass hole", to catch it however it is spaced. A word one language uses every day and another bans, such as French "retard" (late) or the Spanish name Kike, passes on a server whose `locale` is that language. With `moderation.offline.trustPlayerLanguage: true` it also passes for a player whose game language it is. The message then needs more common words of that language than of English, and no English word that aims an insult, such as "you" or "dirty". This is off by default, because players pick their own game language.
- Ads for other servers are blocked on a new install: public IP addresses, addresses with a port, `play.` and `mc.` style addresses, free hosts such as `aternos.me`, and "join myserver.net". Ordinary links are not affected. Let your own address through with `/nmod allow url add <address>`. An upgraded server keeps this off until you set `moderation.offline.blockServerAds: true`.
- IP grabbers and fake giveaway links from a starter list are blocked, including ones written with `(dot)` or `[.]`.
- Anti-spam blocks message floods, the same message again, character floods and command floods, and lets messages in capitals through in lower case. Spam is only blocked; your actions stay for abuse. Tune it under `moderation.spam`.
- Players whose message, sign, book, item name or command is stopped are told why, in their own game language (`moderation.tellPlayers`).
- `/nmod surface chat censor` (`moderation.chat.censorLocalDetections: true`) stars out matched words and lets the rest of the message through.
- Strikes are off on a new install. Turn them on under `moderation.strikes` to act when a player reaches a set count.
- `/nmod surface` shows a clickable menu: stars or a block in chat, and whether to check signs, books, item names and commands, each set to off, monitor, censor or block (all off by default).
- `/nmod cases [player]` lists detections from a local SQLite log. Open one to resolve or dismiss it, allow the word or mute the player.

## Staff tools

- Players with `neomoderation.notify` see each detection in chat. Those who may open cases can click it for that player's history. During a raid, alerts about one player pause after three in 30 seconds, and all alerts after a dozen in 10 seconds or 30 in a minute. A pause ends after a quiet minute or five minutes; then one line says how many were missed. The console and case history still get every one. `moderation.alerts.includeMessage: false` hides the message text.
- `/nmod discord <webhook URL>` sends the same alerts to a Discord channel, batched so a raid cannot flood it, with mentions turned off. `/nmod discord test` checks it, and `/nmod doctor` says when Discord refuses alerts. [Moderator Bot](https://modbot.neomechanical.com/api/invite?src=neomoderation_readme), also by Neomechanical, can moderate that Discord server.
- `/nmod mute <player> [duration]` and `/nmod unmute <player>` mute a player by hand, with no other plugin. A mute covers public chat, private messages (`/msg`, `/tell`, `/r` and any alias the server has for them, such as EssentialsX's `/m`), `/me`, sending `/mail`, `/teammsg`, mcMMO party chat and the rest of `scannedCommands`. Channel chat other plugins add, such as TownyChat's, is not covered.
- `/nmod allow word|url add <value>` fixes a false positive at once. Allowed phrases and links always win.
- `/nmod preset family|community|minimal` sets how strict the cloud is without touching local rules or actions. Each category also takes its own threshold (0.05 to 0.99) in `config.yml`.
- Raid tools are off until you set `moderation.raid.enabled: true`. Then `/nmod lock` stops chat for everyone but staff until `/nmod lock off`, `/nmod slow <time>` lets each player chat once per that long, `/nmod cases mute <id> <id> ...` mutes the players behind those cases, and new players wait before they can chat (`newcomerChatDelaySeconds`, 30) and post a link (`newcomerLinkDelaySeconds`, 300); set either wait to 0 to skip it. `/nmod status` and a line to staff on join say when a lock or slow mode is on. Both end at restart.
- Moderators with `neomoderation.moderate` get help, status, test, privacy, cases, mute, unmute, lock and slow; settings and the cloud key stay with `neomoderation.admin`.

## What happens on a detection

In **enforce** mode, the default is to block the matching message, tell the player why, alert staff and log a case. There is no automatic mute, kick or chat clear on a new install. In **monitor** mode, detections alert staff and are logged without blocking. Servers upgrading keep their saved actions and strikes.

Change actions with:

```text
/nmod action list
/nmod action add clear
/nmod action add mute 10m
/nmod action add kick
/nmod action add ban
/nmod action remove mute
/nmod action reset
```

Mute durations: `30s`, `5m`, `1h`, `1d` (or bare seconds), up to 30 days. Kick and ban reasons you have not set yourself read in each player's own language.

## Commands

| Command | What it does |
|---------|----------------|
| `/nmod help [2\|3]` | The clickable command menu |
| `/nmod ai [start\|status\|free]` | Explain the free AI checks and start them, see how they are going, or move a running trial to the free plan (`/nmod trial` still works) |
| `/nmod setup <key> [confirm]` | Save a cloud API key (`confirm` when it replaces the free checks); check it with `/nmod doctor` |
| `/nmod status` | What is protected right now |
| `/nmod mode [monitor\|enforce]` | Show or switch local rules between alerting and blocking |
| `/nmod cloudmode [monitor\|enforce]` | Show or switch cloud decisions between alerting and blocking |
| `/nmod test <message>` | Preview how a message would be handled (never acts) |
| `/nmod doctor` | Find setup problems |
| `/nmod cases [player\|id\|page <n>]` | Browse, resolve and dismiss detections |
| `/nmod mute <player> [duration]` / `/nmod unmute <player>` | Mute or unmute a player by hand |
| `/nmod lock [off]` | Stop chat for everyone but staff, or open it again (raid tools) |
| `/nmod slow <time\|off>` | One message per player per that long, such as `5` or `1m` (raid tools) |
| `/nmod cases mute <id> <id> ... [duration]` | Mute the players behind those cases (raid tools) |
| `/nmod discord <webhook URL\|test\|off>` | Send alerts to a Discord channel |
| `/nmod preset <family\|community\|minimal>` | Set how strict the cloud is |
| `/nmod word add\|remove\|list [value]` | Manage banned words |
| `/nmod url add\|remove\|list [value]` | Manage blocked links |
| `/nmod allow word\|url add\|remove\|list [value]` | Manage exceptions (they always win) |
| `/nmod action <list\|add\|remove\|reset>` | Actions after a block (`clear`, `mute`, `kick`, `ban`) |
| `/nmod surface chat <censor\|block>` | In chat: stars instead of the word, or block the message |
| `/nmod surface [sign\|book\|anvil\|command\|all] [off\|monitor\|censor\|block]` | Check signs, books, item names and commands |
| `/nmod import <plugin> [confirm]` | Bring another chat filter's word lists across (shows what it would add first; never an exception that would let a banned word through) |
| `/nmod usage` | Cloud credits, limits and requests |
| `/nmod privacy` | What your settings send, and where |
| `/nmod key <set\|clear> [key]` | Replace or remove the saved key |
| `/nmod on` / `/nmod off` | Turn moderation on or off |
| `/nmod reload` | Reload `config.yml` and the messages |

Aliases: `/neomod`, `/nmod`, `/neomoderation`.

## Languages

Messages ship in English (`en_US`), Spanish (`es_ES`), French (`fr_FR`), German (`de_DE`), Portuguese (`pt_BR`) and Turkish (`tr_TR`). `locale` in `config.yml` sets the console's language, and with `perPlayerLanguage: true` (the default) each player reads messages in their own game language. Edit any text in `plugins/NeoModeration/locale/`; updates replace only the texts you never edited.

## Join notice and one-time lines for admins

`joinNotice` in `config.yml` sends a notice of your own in chat when a player joins. It is off by default; set `enabled: true` and `text`, and choose `everyJoin: true` or a repeat of `intervalDays` days (30 by default). With a repeat in days, each player's UUID and the time they last saw it are kept until it is due again; with `everyJoin` nothing is kept.

Someone with the `neomoderation.admin` permission may see two more things on joining, each once per install and never on the same join. After 7 days: one sentence and three links (follow, star, review). After 3 days, without a cloud key and once the local rules have caught 10 chat messages: how many they caught, what the free AI checks add and send, and a button that explains them. It turns nothing on. `opsFeedbackAsk: false` in `config.yml` turns both off. On a server upgraded from 1.8.0 or older, add that line to the file yourself.

## Compatibility

Tested on Paper 1.18.2 to 26.4.1 (26.4.1 is still a beta), and on Spigot, Purpur and Folia 1.21.11.

NeoModeration compiles against the stable Bukkit API and reaches newer Paper and Folia APIs when they are there, so
one jar covers every version.

## Map-art checks

With a cloud key, a filled map is checked when a player holds it, puts it in an
item frame or right-clicks one in a frame. The picture is read from the server's
memory, so a map drawn a moment ago is checked at once; each picture is checked
once, and drawing on it makes it a new picture. In enforce cloud mode a flagged
map is taken from the player holding it, and a flagged map already hanging in a
frame is taken down without blaming the player who found it. In monitor mode,
staff are alerted instead. Each player can have 30 new pictures checked an hour,
so nobody can use up your credits by drawing maps. A map the cloud cannot check
(the free plan's pictures for the day are used up, the cloud is paused, or the
player has spent their hourly allowance) stays unchecked unless you set
`failClosed: true`, which handles it as a flagged map. Tune it under
`moderation.mapArt` in `config.yml`:

```yaml
moderation:
  mapArt:
    enabled: true
    scanOnHold: true
    scanOnFrameInteract: true
    confiscate: true      # false = alert staff and leave the map
    cacheSize: 1000
    checksPerPlayerPerHour: 30   # 0 = no limit
    failClosed: false     # true = treat a map the cloud cannot check as flagged
```

## Permissions

- `neomoderation.admin`: every `/nmod` command (ops by default); includes `neomoderation.moderate`
- `neomoderation.moderate`: `/nmod help`, `status`, `test`, `privacy`, `cases`, `mute`, `unmute`, `lock` and `slow` (ops by default); speaks through a chat lock and slow mode
- `neomoderation.import`: `/nmod import` (ops by default; included in `neomoderation.admin`)
- `neomoderation.notify`: receive in-game detection alerts (ops by default)
- `neomoderation.bypass`: skip checks

## Notes

- Without a key or a Discord webhook, local rules and anti-spam run and no chat or map content leaves your server. bStats reports technical metrics and aggregate buckets: configuration, cloud state, detections, the detection rate and chat messages a day, how many words are allowed, and the share of online players in another language; it sends no chat, player names or API keys. Turn reporting off in `plugins/bStats/config.yml`.
- With a key, checked chat is sent to `https://api.neomechanical.com/v1/events` with `no_store` retention and training turned off. Details: [PRIVACY.md](PRIVACY.md).
- Cloud failures and a busy cloud follow `moderation.chat.failOpen` (true by default). In cloud enforce mode, fail-closed blocks that message without strikes, mutes or other punishment. In cloud monitor mode it goes through; local rules still run.
- In cloud monitor mode (where the free AI checks start) a message goes through at once and is checked in the background. In enforce mode it waits for the answer, at most 2.5 seconds. Eight cloud requests run at once with a short queue behind them. Map checks run two at a time and never check the same map twice at once.
- Keys and webhook URLs typed into `/nmod setup`, `/nmod key set` and `/nmod discord` are kept out of the server log.
- Edit `plugins/NeoModeration/config.yml` for advanced options.

## Hosting partner

Need a server host? [RealisticNode](https://realisticnode.com/neomoderation) hosts Minecraft servers; the code NEOMODERATION takes 10% off. We earn a share if you buy through this link.

## Maintainers

There is no CI. GitHub Actions is off for this repository, so do not add a workflow or rely on
one. Before every push, run `mvn -B clean verify` with Java 17 to 21 (set `JAVA_HOME` if your
default Java is another version); it builds the plugin and runs every test. Then run the public
integrity check with the maintainers' pattern, which is not kept in this repository:
`PUBLIC_INTEGRITY_PATTERN='<pattern>' PUBLIC_INTEGRITY_BASE_SHA=$(git merge-base origin/main HEAD) bash .github/scripts/public-integrity-check.sh .`
It fails when a new commit message, a file path or a tracked file matches the pattern.

The maintainers keep the release procedure outside this repository.
