NeoModeration by Neomechanical is a free chat filter for Minecraft servers. It stops swearing, slurs, server ads, scam links and spam from the first start, with no account.

[About 95 servers run it](https://bstats.org/plugin/bukkit/NeoModeration/32542).

![A staff alert: NeoModeration blocks a server ad and tells staff why](https://raw.githubusercontent.com/Neomechanical/NeoModeration/main/assets/screenshots/staff-alert-close.png)

## Install

1. Put the jar in `plugins/` and restart. It needs Java 17 or newer.
2. Type a swear word in chat. It is stopped and you are told why.
3. Run `/nmod allow url add play.yourserver.net` so players can share your own address.

A rank with the `*` permission skips the filter: test with `/nmod test` or a normal player.

## What it stops

- Swearing and slurs, also written `b4dw0rd` or `b a d w o r d`. "Assignment" stays clean.
- Ads for other servers: IP addresses, `play.` addresses and `join myserver.net`.
- Scam and IP-grabber links. Discord invites pass until you run `/nmod url add discord.gg`.
- Spam: floods, repeats and `aaaaaaaaaa`. Messages in capitals go out in lower case.

To show `****` in place of a bad word: `/nmod surface chat censor`. Players can still read the original by pointing at the mark beside the line; blocking hides it.

## What your staff get

- An alert in chat with who, what and why, and in Discord with `/nmod discord`.
- Everything it caught in `/nmod cases`, with buttons to mute the player or allow the word.
- Nobody is muted, kicked or banned until you set `/nmod action`.
- Checks for signs, books, item names and private messages, off until you turn them on in `/nmod surface`.

Coming from another chat filter? `/nmod import PLUGIN` copies its words across once you confirm.

## Optional AI checks

`/nmod ai start` also catches insults and threats with no swear word, free for up to 2,000 chat messages and 2,160 map pictures a day, with no account and no end date. It only alerts your staff until you run `/nmod cloudmode enforce`. Each message and map picture goes to Neomechanical with the player's name and UUID: [what is sent](https://github.com/Neomechanical/NeoModeration/blob/main/PRIVACY.md). Without this or Discord alerts, no chat leaves your server; bStats gets only counts and settings.

Need more? Run `/nmod ai status` in game and press "Keep cloud moderation".

## Versions

Tested on Paper 1.18.2 to 26.4.1 (26.4.1 is still a beta), and on Spigot, Purpur and Folia 1.21.11. Messages and word lists are in English, Spanish, French, German, Portuguese and Turkish.

## Links

- [Setup guide](https://github.com/Neomechanical/NeoModeration#setup)
- [NeoModeration on our site](https://neomechanical.com/neomoderation?src=neomoderation_curseforge)
- [Ask a question on Discord](https://discord.gg/cxvHAQRJPk)
- [Report a problem](https://github.com/Neomechanical/NeoModeration/issues)
- [Source code](https://github.com/Neomechanical/NeoModeration)

## Hosting partner

Need a server host? [RealisticNode](https://realisticnode.com/neomoderation) hosts Minecraft servers; the code NEOMODERATION takes 10% off. We earn a share if you buy through this link.
