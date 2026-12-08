# Chess Reviews — Linux desktop

Review your Chess.com and Lichess games with Stockfish, train on your mistakes, solve puzzles, learn openings and play
Maia, on the Linux desktop. This is the desktop build of the Android app
([naveeens/chess_reviews](https://github.com/naveeens/chess_reviews)): the same Kotlin + Compose code running on
Compose Desktop (JVM), with a desktop layout and keyboard shortcuts. Everything is unlocked and there is no billing.

Free software under the GPL v3 or later; see [Licence](#licence).

## Run / install

- Run from source: `./gradlew run`
- Build the package: `./gradlew packageDeb` → `build/compose/binaries/main/deb/chess-reviews_1.7.0_amd64.deb`
- Install: `sudo apt install ./build/compose/binaries/main/deb/chess-reviews_1.7.0_amd64.deb` (then "Chess Reviews" is in the app menu)
- Tests: `./gradlew test` (the Android project's unit tests, plus `desktop/ScreenshotTest`, which only runs when
  `CHESS_SHOTS=<dir>` is set; add `CHESS_LICHESS_USER=<name>` for the import-and-review run, and set `XDG_DATA_HOME` so it
  doesn't touch your real data)

## Engine

Stockfish 19 (official `stockfish-linux-x86-64-universal`) is in `appres/linux-x64/stockfish` (not in git, 100 MB) and is
bundled into the package. Lookup order: bundled → `$CHESS_STOCKFISH` → `stockfish` on `PATH` → `/usr/games/stockfish`.
Desktop uses up to 8 threads and 256 MB hash.

Stockfish is not in this repository. To build the package from a fresh clone, download Stockfish for Linux x86-64 from
https://stockfishchess.org/download/ and save the binary as `appres/linux-x64/stockfish` (executable). To only run from
source, a `stockfish` on `PATH` (e.g. `sudo apt install stockfish`) is enough.

## Desktop layout

Keyboard shortcuts (`ui/desktop/Desktop.kt`, `ShortcutDispatcher`) are off while a text field has the keyboard: every
field carries `Modifier.typingField()`, and there Escape lets go of the field instead of going back. Mark any new field.

At 900dp wide and up the app uses `ui/desktop/` (a sidebar, the games table, the list beside an open game from 1400dp,
the board sized to the window with the evaluation bar beside it); narrower, it is the phone layout.
Keys: ← → step, ↑/Home and ↓/End go to the start and end, F flips, Space / Shift+Space next / last key moment (review),
Enter opens the board from the summary, Ctrl+V opens a PGN or FEN (analysis), Esc / Alt+← / mouse back button go back,
the mouse wheel over the board steps through moves. The window's size and place are remembered.
At a review's last move and on its summary, "Next game" (or N) opens the game after it in the Games list, in the
order and filters the list had when the game was opened (`ui/desktop/NextGame.kt`); an unreviewed one is reviewed as it opens.
Games can be filtered by length (short up to 20 moves, medium, long, very long over 60) and sorted longest or shortest
first; the move count is worked out from each PGN (`countMoves` in `ui/GameQuery.kt`) and shown on each row.
A game that ended before the first move (resigned or aborted at once) is marked "No moves" and is never offered for review:
not in the batch, "Not reviewed yet", or Insights' count of unreviewed games (`GameItem.played`/`toReview`).

Beside the board, the moves are a scorebook (`ui/NotationPanel.kt`, rows from `model/Notation.kt`): the main line in
numbered pairs with grades and clock times, variations indented under their move and foldable, comments in italics.
Right-click a move to promote its variation, delete from it, copy the line or the PGN, or (analysis) edit its comment.
In a review only your own variations can be promoted or deleted, never the game's moves.

## Mistakes and Puzzles

The board in both drills is free, as on the analysis board (`ui/FreeBoard.kt`): every move, by either side, stays in a
move list with its variations, and ← → Home End (or the step buttons) go back and forth. The first move from a card's
position is the answer and is scored as before; after a wrong one you can go back and find the move (it says so, and the
card still counts as missed). A puzzle answers your moves while you are on its line, and its line stays the main one. Once
answered, the evaluation bar comes on and each move you play on is graded. The card's lines ("Best", "Yours", "In the
game", "Solution", "What follows") are added to the moves as variations and played through. After a wrong move (or a good one that is not the best), **Show best** plays the best line on the board from the position (again: back to your move). Once answered, **Retry** starts the card or puzzle again from its first position, fresh (no arrow, no lines), and the retry is not counted; **Next** goes on.

### Practice sets (mistakes and puzzles)

The menu by the drill's title (`ui/PractiseMenu.kt`; settings `practiseSize`, `practiseOrder`) sets how many positions a set
has (10, 20, 50 or endless; 50 by default) and the order: **Mixed** (default: due again and never tried by turns, until one
kind runs out, then the rest of the other; `PractiseOrder.arrange`), New first or Due first. Due ones come longest waiting
first, new mistakes costliest first, new puzzles in the set's order. Puzzles have no daily limit on new ones any more.
A set is read 50 at a time (`TrainViewModel.CHUNK`), so an endless one starts at once; the header shows "12 of 50".
A position got wrong at the first go comes back 4 positions later in the same set, "Back again", and that go isn't counted.

### Overview of your mistakes

Your mistakes opens on an Overview (`ui/MistakeOverview.kt`, `db/MistakeStats.kt`); the header switches to the List.
- Tiles: due again (practised, due now) with Practise; practised and learned; right first time over 30 days; streak.
- By phase: each phase's positions by kind (blunders, misses, mistakes, inaccuracies), practised / due / learned, and
  blunders + mistakes + misses per 100 moves in your games, last 30 days against the 30 before; Practise per phase.
- Are you making fewer?: that rate per phase over the last 10 whole weeks.
- Practice, last 14 days: answers per day and the wrong ones, from the `answer` table.
- Where they are: phase × kind counts and average cost; a cell opens the List filtered. You keep missing: most-missed cards.

The `answer` table (database version 5) logs every answer to a card or puzzle as it is given (a retry is not one). On
upgrade it is filled from what each card held (its answers and misses, all at its last answer's time).
"Due" on the Train page and in the header now means practised positions due again; new ones are in the Overview and List.

### The list of your mistakes

Your mistakes opens on a list of every mistake of yours that can be practised (`ui/MistakeList.kt`, `db/MistakeLibrary.kt`,
`CardRepository.getLibrary`), crds-style:
- Filters: phase (Opening / Middlegame / Endgame, from the phase stored with each move) and kind (Blunders / Mistakes / Misses / Inaccuracies).
- Health: New (never practised), Weak (wrong the last time), Okay (on its way), Steady (box 4 and up, the old "learned").
  The bar shows the phase and kind picked, and each health is a filter of its own.
- Sort: costliest or newest.
- **Practise N** makes a set from the view. Clicking a row practises that one position.
- Back from a set goes to the list, read again. Scheduling (the Leitner boxes) is unchanged.

## Playing Maia with an opening

The Play setup has an Opening choice (`play/Prep.kt`). "Any" is Maia as before. A system: Maia plays the London, the Colle
or the Stonewall as White, or a King's Indian set-up, the Caro-Kann (the Slav against 1. d4) or the Sicilian with ...e6 as
Black; you take the other side. The White systems and the King's Indian are set-ups, squares Maia aims its pieces at in
about their order ("e3:Bf4": e3 waits for the bishop), whatever you play; the Caro-Kann and the Sicilian are trees of
lines. Or one of your lessons, bundled or saved: you play the lesson's side and Maia answers with the lesson's moves,
choosing at each branch by what players of its rating play, leaning to the lines you have met least (counted under
`play.prep.seen.v1`). The lesson screen's "Play the lesson against Maia" starts one.

Maia keeps to the prep naturally: its first move always does, and after that the prep's moves get 95% of its choice, the
rest going by its own odds, unless next to nobody at its rating would play the prep's move. Once you or Maia leave the
line, or it ends, Maia plays on its own. A line under the moves says where you are ("You left your line with 6. Nc3. It
has 6. Nf3."), the game's PGN gets a `Prep` header and a comment where the prep ended, and the setup shows your record
with that opening. Prep games count towards the auto level when they start from the usual position.

When a game against Maia ends it is reviewed by itself (Settings › Play › "Review my games against Maia"), with the app's
own engine, whose cache already has the positions looked at while you played; the finished card shows the result in a
line ("Accuracy 84 · 1 mistake · the first at move 14") and the mistakes go to Train like any game's. Other batch reviews
wait while a game is on (the bar says so) and carry on after.

## Batch review

In Games, the tick-list button (or Ctrl+click, Shift+click, Ctrl+A) picks games; the play-list button reviews the newest
N unreviewed games in view, so the filters choose which. The batch (`review/BatchReviewer.kt`) runs in the background with
a Stockfish process of its own, alongside the live analysis (the two share the cores), and shows along the foot of the
window with pause, resume and cancel. What is left of an unfinished batch is kept and offered, paused, on the next start.
The keys of the last finished batch are saved under `batch.last` in the `kv` table.

Each reviewed move is saved with its phase (`review/GameFacts.kt`: endgame at six or fewer pieces besides kings and pawns,
opening while in book or undeveloped, else middlegame), the clock after it and the time it took (from `%clk`), and the game
with its time control and whether it ended on time. Reviews saved before this were filled in once from their PGNs.

## Insights

A sidebar page over every reviewed game (`insights/`): accuracy, score and blunders/mistakes a game against the period
(or the N games) before, accuracy game by game, time management (the clock by phase against the opponents', running
short, games ending on time and how you stood then, long thinks), accuracy and errors by phase, piece, time left on the clock and opponent
strength, time taken over the move, how the position stood (winning … lost) and what kind of move was best (mate, check,
capture, quiet); converting winning positions and saving lost ones, punishing the opponent's mistakes, the checks and
captures missed, endgames by the pieces left, where losses were decided (one move, a slide, on time, resigned), how
the game after a win or a loss went and how play holds up through a sitting (from every game in the list, reviewed or
not), openings as White and Black, and the costliest moves (a click on any move opens the game there). "Practise"
sends a card's positions to Train's mistakes drill (`TrainViewModel.practise`). Filters: period,
last N games, time control, colour, site, last batch. It says how many games in view aren't reviewed and offers them to
the batch; the download button exports the games in view as CSV. A finished batch's "See insights" opens it on that batch.
Reviews made under an older grading (`RULES_VERSION`) are left out until they are reviewed again.

## Data

`~/.local/share/chess-reviews/` (`chess_reviews.db`, `prefs/*.properties`, your own lessons). Delete it to start fresh.

## How the port works

- `src/main/kotlin/wrklabs/chess/` is copied from the Android app with small edits (marked by what they replace).
- `src/main/kotlin/android/…`, `androidx/…` and `src/main/java/android/database/Cursor.java` are small desktop
  stand-ins for the Android APIs the code uses: SQLite (sqlite-jdbc), SharedPreferences (.properties files), the
  clipboard, Toast, BackHandler (Escape, Alt+Left or the mouse's back button), and the pickers (a file dialog; "Paste
  a screenshot" instead of the camera when reading a board from a picture).
- Sounds are the same MP3s, decoded with JLayer.
- Pieces: the app's own set ("Wrklabs", the default) is drawn by `tools/pieces.py`, which writes
  `res/drawable/ic_piece_*.xml`; change the script and run it again rather than editing those files. The Android app's
  cburnett set (`ic_chess_*.xml`) is the other choice in Settings > Board > Pieces. `PieceSheetTest` renders every
  piece on every board colour (`CHESS_SHOTS=dir CHESS_PIECE_SIZE=130 ./gradlew test --tests '*PieceSheetTest'`).
- Icon: `tools/icon.py` writes the mark (the Android app's rook and bishop, with the Wrklabs knight in front) as a
  vector; `CHESS_ICON=1 ./gradlew test --tests '*IconTest'` renders it to `icon-square.png` and the rounded `icon.png`
  and `src/main/resources/icon.png`.
- To bring over later Android changes: copy the changed files from `app/src/main/java/wrklabs/chess` and rebuild;
  the files with desktop edits are `Graph.kt`, `Main.kt` (new), `R.kt` (new), `billing/ProAccess.kt`,
  `sound/SoundPlayer.kt`, `engine/StockfishEngine.kt` (`locateBinary`, threads/hash), `scan/BoardScanner.kt` (`decode`),
  `classifier/MoveClass.kt` (colour parsing), `ui/MainScreen.kt` + `ui/PlayDrill.kt` (ViewModel factories),
  `ui/PieceDrawable.kt`, `ui/ChessboardView.kt`, `ui/theme/Type.kt`, `ui/BoardShell.kt` (`boardCap`),
  `ui/BoardEditor.kt`, `ui/OpeningsDrill.kt`, `ui/SettingsScreen.kt`, `ui/ReviewScreen.kt` (Pro UI removed, keys, summary width),
  `ui/MainScreen.kt` (desktop switch), `ui/GamesScreen.kt` (table), `ui/TrainScreen.kt` (grid), `ui/AnalysisScreen.kt` (keys),
  `ui/Kit.kt` (cursor, tooltips), `importer/OnlineFetcher.kt` (Lichess clocks and openings),
  `importer/PgnParser.kt` (`%clk` clocks), `ui/ReviewViewModel.kt` + `ui/AnalysisViewModel.kt` (clocks, promote/delete,
  analysis keeps a PGN's variations), `ui/BoardShell.kt` (`notation` slot); new: `model/Notation.kt`, `ui/NotationPanel.kt`.
  Batch review: `review/ReviewService.kt` (phase, clocks, backfill), `db/GameRepository.kt` (`updateFacts`), `Graph.kt`,
  `ui/GamesScreen.kt` (selecting), `ui/ReviewViewModel.kt` (`reloadStored`); new: `review/BatchReviewer.kt`,
  `review/GameFacts.kt`, `ui/desktop/BatchBar.kt`.
  Insights: new `insights/`; `db/GameRepository.kt` (`getAllMoves`), `ui/ReviewViewModel.kt` (`seekToMove`),
  `ui/GamesScreen.kt` (`FilterChipMenu` internal), `ui/desktop/DesktopMain.kt` (page).
  Next game: `ui/ReviewScreen.kt` (`NextGame`, N), `ui/desktop/DesktopMain.kt`; new `ui/desktop/NextGame.kt`.
  Free drill board: `ui/TrainViewModel.kt`, `ui/PuzzleViewModel.kt`, `ui/TrainScreen.kt`; new `ui/FreeBoard.kt`.
  Maia with an opening, and its games reviewed: `ui/PlayViewModel.kt`, `ui/PlayDrill.kt` (Opening card, prep line,
  review line), `play/PlayStore.kt` (`prep`, seen counts), `play/PlayGame.kt` (PGN comments and headers),
  `play/PlayLaunch.kt` (`prep`), `ui/OpeningsDrill.kt` (play the lesson), `review/BatchReviewer.kt` (`auto`, `hold`),
  `ui/desktop/BatchBar.kt`, `settings/AppSettings.kt` + `ui/SettingsScreen.kt` (`reviewPlayed`); new `play/Prep.kt`.
  Length: `ui/GameQuery.kt` (`LengthFilter`, `countMoves`, sorts), `ui/GamesViewModel.kt` (`GameItem.moves`), `ui/GamesScreen.kt` (chip, column).
  Piece sets: `settings/AppSettings.kt` (`PieceSet`), `ui/PieceDrawable.kt`, `ui/SettingsScreen.kt` (picker),
  `ui/MainScreen.kt`, `Graph.kt`; new: `tools/pieces.py`, `res/drawable/ic_piece_*.xml`.

## Licence

GPL-3.0-or-later, as the Android app. See `LICENSE`, and `NOTICE` and `SOUNDS.md` for the code and material this app
builds on (Rookahead, fenshot and tensorflow_chessbot, Maia-3, Stockfish, the Lichess sounds, puzzles and openings).
