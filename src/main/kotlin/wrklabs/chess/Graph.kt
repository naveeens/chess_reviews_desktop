package wrklabs.chess

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import wrklabs.chess.billing.ProAccess
import wrklabs.chess.db.AppDatabaseHelper
import wrklabs.chess.db.CardRepository
import wrklabs.chess.db.GameRepository
import wrklabs.chess.db.KvRepository
import wrklabs.chess.db.PuzzleRepository
import wrklabs.chess.engine.StockfishEngine
import wrklabs.chess.maia.MaiaEngine
import wrklabs.chess.review.ReviewService
import wrklabs.chess.settings.SettingsStore

/** The app's long-lived parts, made once: the settings, the database and the engine. */
object Graph {
    lateinit var settings: SettingsStore
        private set
    lateinit var games: GameRepository
        private set
    lateinit var cards: CardRepository
        private set
    lateinit var puzzles: PuzzleRepository
        private set
    lateinit var kv: KvRepository
        private set
    lateinit var engine: StockfishEngine
        private set
    lateinit var reviews: ReviewService
        private set
    lateinit var maia: MaiaEngine
        private set
    lateinit var imported: wrklabs.chess.db.ImportedRepository
        private set
    /** Reviews many games in the background, with a Stockfish of its own. */
    lateinit var batch: wrklabs.chess.review.BatchReviewer
        private set
    lateinit var scanner: wrklabs.chess.scan.BoardScanner
        private set
    lateinit var play: wrklabs.chess.play.PlayStore
        private set
    lateinit var pro: ProAccess
        private set
    private var ready = false

    fun init(context: Context) {
        if (ready) return
        val app = context.applicationContext
        val db = AppDatabaseHelper.getInstance(app)
        settings = SettingsStore(app)
        wrklabs.chess.ui.currentPieceSet.value = settings.value.pieceSet
        games = GameRepository(db)
        cards = CardRepository(db)
        puzzles = PuzzleRepository(db, app)
        kv = KvRepository(db)
        engine = StockfishEngine(app)
        reviews = ReviewService(app, engine, games)
        batch = wrklabs.chess.review.BatchReviewer(app, games, kv, settings)
        maia = MaiaEngine(app)
        scanner = wrklabs.chess.scan.BoardScanner(app)
        imported = wrklabs.chess.db.ImportedRepository(db)
        play = wrklabs.chess.play.PlayStore(kv, imported)
        pro = ProAccess(app)
        wrklabs.chess.sound.SoundPlayer.init(app)
        ready = true
    }

    fun shutdown() {
        if (!ready) return
        engine.destroy()
        batch.close()
        maia.close()
        scanner.close()
        ready = false
    }
}
