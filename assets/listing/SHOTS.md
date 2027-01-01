# Gallery screenshots

Modrinth's wording is in `summary-modrinth.txt` (256 characters at most) and Hangar's own summary is
`summary-hangar.txt` (120 at most); both are covered by `ListingCopyTest`. SpigotMC and the shared summary use
`summary.txt` (100 at most).

## Pictures still to take

A real Minecraft client is needed, so none is faked here. Use a test server with this release and the default config,
in English, GUI scale 3, cropped to the chat, with no player names beyond a neutral test name. The caption goes above
each picture.

1. `shot-player.png`, "What the player sees": the player's own line after a swear word is stopped.
2. `shot-staff.png`, "What your staff see": the alert for that same message.
3. `shot-cases.png`, "Everything it caught": `/nmod cases` with one case open and its buttons.
4. `shot-test.png`, "Try any message safely": `/nmod test` with an ordinary sentence.

Pictures 1 and 2 go above the first heading, 3 and 4 after "What your staff get". The same four go on every store and
in Modrinth's gallery. Then retake `staff-alert-close.png`: it was taken before 1.8.0 made the reason light grey, so its
last words are darker than they are in the game.
