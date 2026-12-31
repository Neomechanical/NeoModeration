# Gallery screenshots and banner (NeoModeration#19)

Modrinth's wording is in `summary-modrinth.txt` (256 characters at most) and Hangar's own summary is
`summary-hangar.txt` (120 at most); both are covered by `ListingCopyTest`. SpigotMC and the shared summary use
`summary.txt` (100 at most).

## Screenshots still to take

A real Minecraft client is needed, so none is faked here. On a Paper 26.x test server with the default config,
as an op, in English and then one other language (`locale: de_DE`):

1. `shot-blocked-message`: a player's blocked message and the staff alert beside it
2. `shot-cases`: `/nmod cases`, then one opened case with its buttons
3. `shot-surface`: `/nmod surface`
4. `shot-test-badword`: `/nmod test badword`
5. `shot-first-join-admin`: the first-join card an admin reads

Name files `<shot>-en.png` and `<shot>-de.png` here, 1920x1080 with the chat scaled up (GUI scale 3), no player
names beyond a neutral test name. Every site then shows the same pictures.
