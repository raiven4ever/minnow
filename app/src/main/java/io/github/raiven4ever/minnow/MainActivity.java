package io.github.raiven4ever.minnow;

import static io.github.raiven4ever.minnow.Screen.*;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

public class MainActivity extends Activity {
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor();
    private static final ExecutorService PREDICTION = Executors.newSingleThreadExecutor();
    private static final int LIMIT = 512 * 1024;
    private Store store;
    private Engines engines;
    private volatile int generation;
    private boolean home, busy;
    private Survival session;
    private Analysis analysis;
    private Chess.Move pending;
    private boolean foreground;
    private long slideEnd;
    private Screen screen;
    private ChessView board;
    private TextView status, progress, feedback, action, more;
    private int selected = -1;
    private AlertDialog promotion;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (android.os.Build.VERSION.SDK_INT >= 33)
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, () -> {
                        if (home) moveTaskToBack(true);
                        else home("");
                    });
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        store = new Store(getApplicationContext());
        engines = new Engines(getApplicationContext());
        if (saved != null && saved.getBoolean("playing")) start(saved);
        else if (saved == null && hasShare(getIntent())) read(getIntent());
        else home("");
    }

    private static boolean hasShare(Intent intent) {
        // Android can relaunch a task from the original SEND intent with its extras stripped.
        return Intent.ACTION_SEND.equals(intent.getAction())
                && (intent.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0
                && (intent.hasExtra(Intent.EXTRA_TEXT) || intent.hasExtra(Intent.EXTRA_STREAM)
                    || intent.getClipData() != null || intent.getData() != null);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (hasShare(intent)) read(intent);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("playing", session != null && session.outcome() == null);
        if (pending != null) {
            state.putLong("exercise", session.id());
            state.putString("line", session.line());
            state.putString("move", pending.uci());
        }
    }

    @Override protected void onStart() {
        super.onStart();
        foreground = true;
        resumeTurn();
    }

    @Override protected void onStop() {
        foreground = false;
        stopAnalysis();
        super.onStop();
    }

    private void stopAnalysis() {
        if (analysis != null) analysis.cancel();
        analysis = null;
    }

    @Override protected void onDestroy() {
        stopAnalysis();
        generation++;
        WORK.execute(() -> { engines.close(); store.close(); });
        super.onDestroy();
    }

    @android.annotation.SuppressLint("GestureBackNavigation") // Only Android 12 and older use this path.
    @Override public void onBackPressed() {
        if (home) super.onBackPressed();
        else home("");
    }

    private Screen page() {
        stopAnalysis();
        pending = null;
        slideEnd = 0;
        generation++;
        if (promotion != null) promotion.dismiss();
        home = busy = false;
        session = null;
        selected = -1;
        board = null;
        screen = new Screen(this);
        return screen;
    }

    interface Task<T> { T run(int ticket) throws Exception; }

    private <T> void work(Task<T> task, Consumer<T> done) {
        busy = true;
        int ticket = ++generation;
        WORK.execute(() -> {
            if (ticket != generation) return;
            try {
                T value = task.run(ticket);
                runOnUiThread(() -> {
                    if (ticket != generation) return;
                    busy = false;
                    done.accept(value);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (ticket != generation) return;
                    busy = false;
                    String message = e instanceof IllegalArgumentException || e instanceof IOException
                            ? e.getMessage() : "Could not save or load training data.";
                    if (e instanceof SecurityException || e instanceof FileNotFoundException)
                        message = "Cannot open this file. Choose the PGN again.";
                    if (session != null) {
                        if (pending != null && e instanceof CancellationException) {
                            resumeTurn();
                            return;
                        }
                        render();
                        status.setText(message);
                        if (pending != null)
                            button("Retry analysis", null, () -> submit(pending));
                        else if (session.phase() == Survival.Phase.OPPONENT)
                            button("Retry Maia", null, this::opponent);
                    } else {
                        Screen ui = page();
                        ui.heading("Minnow");
                        ui.space();
                        ui.text(message, 18, INK, 500, 16);
                        ui.space();
                        ui.action("Import PGN", "upload_file", true, this::pick);
                        ui.action("Home", null, false, () -> home(""));
                    }
                });
            }
        });
    }

    private void home(String message) {
        Screen ui = page();
        home = true;
        ui.heading("minnow");
        ui.space();
        ui.text("Your training",24, INK,900,8);
        TextView count = ui.text("…",32,GREEN,900,28);
        TextView label = ui.text("Positions to train",18,INK,500,2);
        TextView detail = ui.text(message,18,MUTED,400,28);
        ui.space();
        ui.text("You can also share a PGN from Chess.com.",14,MUTED,500,8);
        work(ticket -> {
            engines.close();
            return store.pending();
        }, n -> {
            count.setText(String.valueOf(n));
            if (n == 1) label.setText(R.string.position);
            if (message.isEmpty() && n == 0)
                detail.setText(R.string.empty_queue);
            ui.action("Survive", null, true, n == 0 ? null : this::start);
            ui.action("Import PGN", "upload_file", n == 0, this::pick);
        });
    }

    private void pick() {
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 1);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == 1 && result == RESULT_OK && data != null) read(data);
    }

    private String payload(Intent intent) throws IOException {
        Uri uri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
        if (uri == null) uri = intent.getData();
        if (uri == null && intent.getClipData() != null && intent.getClipData().getItemCount() > 0)
            uri = intent.getClipData().getItemAt(0).getUri();
        if (uri == null) {
            CharSequence text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
            if (text == null && intent.getClipData() != null && intent.getClipData().getItemCount() > 0)
                text = intent.getClipData().getItemAt(0).getText();
            if (text != null && text.length() <= LIMIT) return text.toString();
            throw new IOException("Share the game as PGN text or a .pgn file.");
        }
        if (!"content".equals(uri.getScheme())) throw new IOException("Choose a PGN using the file picker.");
        try (InputStream in = getContentResolver().openInputStream(uri);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            if (in == null) throw new IOException("Cannot read game.");
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) != -1) {
                if (out.size()+n > LIMIT) throw new IOException("Choose one game under 512 KB.");
                out.write(buffer,0,n);
            }
            return out.toString(StandardCharsets.UTF_8.name());
        } catch (SecurityException ex) { throw new IOException("Choose the file again to grant access."); }
    }

    private record Import(Pgn game, String saved) {}

    private void read(Intent intent) {
        page().heading("Import PGN");
        screen.text("Reading game…",18,INK,500,36);
        work(ticket -> new Import(new Pgn(payload(intent)), store.name()), data -> {
            Pgn game = data.game();
            Boolean known = game.identify(data.saved());
            if (known != null) {
                analyze(game, known, false);
                return;
            }
            Screen ui = page();
            ui.heading("Import PGN");
            ui.text("Which player are you?",24,INK,900,36);
            boolean first = data.saved() == null;
            ui.text(first ? "We’ll remember your choice for future imports."
                    : "Neither player matches " + data.saved() + ". Choose your side for this game.",18,MUTED,400,14);
            CheckBox save = new CheckBox(this);
            save.setChecked(first);
            if (!first) {
                save.setText(R.string.remember);
                save.setTextSize(16);
                save.setMinHeight(ui.dp(48));
                ui.add(save,20,16);
            }
            ui.space();
            ui.action("White   ·   " + game.white,null,false,() -> analyze(game,true,save.isChecked()));
            ui.action("Black   ·   " + game.black,null,false,() -> analyze(game,false,save.isChecked()));
            ui.space();
            ui.action("Cancel",null,false,() -> home(""));
        });
    }

    private void analyze(Pgn pgn, boolean white, boolean remember) {
        Screen ui = page();
        ui.heading("Import PGN");
        ui.space();
        ui.text("Analyzing game",24,INK,900,8);
        ui.text("Stockfish is checking your moves for blunders.",18,MUTED,400,12);
        String name = white ? pgn.white : pgn.black;
        ui.text(name + (white ? " · White" : " · Black"),14,GREEN,500,32);
        TextView count = ui.text("…",32,INK,900,8);
        ProgressBar bar = ui.add(new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal),20,12);
        ui.text("Your moves analyzed",14,MUTED,500,8);
        ui.space();
        ui.text("This runs on your device.",14,MUTED,500,8);
        ui.action("Cancel import",null,false,() -> home(""));
        work(ticket -> {
            if (remember) store.remember(name);
            if (store.contains(pgn.key(white))) return "This game has already been imported.";
            Map<Integer,Evaluation> found = pgn.extract(white, (c,m) -> engines.evaluate(c,m,Stockfish.Mode.IMPORT), (i,n) -> {
                if (ticket != generation) throw new CancellationException();
                runOnUiThread(() -> {
                    if (ticket != generation) return;
                    count.setText(getString(R.string.progress, i, n));
                    bar.setMax(n);
                    bar.setProgress(i);
                });
            });
            if (ticket == generation) store.add(pgn, white, found);
            return found.isEmpty() ? "No blunders found in this game."
                    : found.size() + (found.size() == 1 ? " new position added." : " new positions added.");
        }, this::home);
    }

    private void start() { start(null); }

    private void start(Bundle saved) {
        page().heading("Survival");
        work(ticket -> store.resume(), active -> {
            if (active == null) { home(""); return; }
            session = active;
            if (saved != null && active.phase() == Survival.Phase.PLAYER
                    && saved.getLong("exercise") == active.id() && active.line().equals(saved.getString("line")))
                pending = active.board().resolve(saved.getString("move"));
            progress = screen.header(() -> home(""));
            status = screen.text("",16,MUTED,500,4);
            status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            board = screen.add(new ChessView(this,null),0,14);
            board.orient(active.start().white);
            board.setListener(this::tap);
            feedback = screen.text("",18,INK,900,16);
            feedback.setMinHeight(screen.dp(36));
            feedback.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            more = screen.text("",18,INK,500,4);
            screen.space();
            action = screen.action("",null,true,() -> {});
            render();
            resumeTurn();
        });
    }

    private void button(String title, String symbol, Runnable click) {
        action.setVisibility(View.VISIBLE);
        action.setText(title);
        screen.icon(action,symbol,0xffffffff);
        action.setOnClickListener(v -> { if (!busy) click.run(); });
    }

    private void tap(int square) {
        if (busy || pending != null || session == null || session.phase() != Survival.Phase.PLAYER) return;
        Chess c = session.board();
        for (Chess.Move m : c.legal()) {
            if (m.from() != selected || m.to() != square) continue;
            if (m.promotion() == '.') submit(m);
            else {
                String pieces = c.white ? "QRBN" : "qrbn";
                promotion = new AlertDialog.Builder(this).setTitle("Promote pawn")
                        .setItems(new String[]{"Queen","Rook","Bishop","Knight"}, (d,i) ->
                                submit(new Chess.Move(m.from(),m.to(),pieces.charAt(i)))).show();
            }
            return;
        }
        char piece = c.board.charAt(square);
        selected = square != selected && piece != '.' && Character.isUpperCase(piece) == c.white ? square : -1;
        showBoard();
    }

    private void resumeTurn() {
        if (!foreground || busy || session == null) return;
        if (session.phase() == Survival.Phase.PLAYER && analysis == null) {
            if (pending != null) submit(pending);
            else {
                analysis = new Analysis(session.board(), engines, Stockfish.SURVIVAL_DEPTH);
                analysis.start(WORK, PREDICTION);
            }
        } else if (session.phase() == Survival.Phase.OPPONENT) {
            int ticket = generation;
            board.postDelayed(() -> {
                if (ticket == generation && foreground && !busy) opponent();
            }, Math.max(0, slideEnd - android.os.SystemClock.uptimeMillis()));
        }
    }

    private void submit(Chess.Move move) {
        Survival before = session;
        long start = android.os.SystemClock.uptimeMillis();
        boolean retry = pending != null && analysis != null;
        if (pending == null) slideEnd = start + ChessView.SLIDE_MS;
        if (analysis == null) analysis = new Analysis(before.board(), engines, Stockfish.SURVIVAL_DEPTH);
        Analysis turn = analysis;
        boolean ready = !retry && turn.submit(move);
        pending = move;
        selected = -1;
        action.setVisibility(View.GONE);
        feedback.setText("");
        feedback.setContentDescription(null);
        screen.icon(feedback, null, INK);
        showBoard();
        status.setText(before.board().san(move));
        update(() -> {
            Evaluation grade = turn.grade();
            android.util.Log.d("Minnow", "Grade readyAtSubmit=" + ready + " latency="
                    + (android.os.SystemClock.uptimeMillis() - start) + " ms");
            return before.submit(move, grade);
        });
        int ticket = generation;
        board.postDelayed(() -> {
            if (ticket == generation && busy && analysis == turn && pending != null)
                status.setText(getString(R.string.checking, before.board().san(move)));
        }, 250);
    }

    private void opponent() {
        Survival before = session;
        action.setVisibility(View.GONE);
        status.setText(R.string.maia_thinking);
        update(() -> before.reply(engines.reply(before.board())));
    }

    private void update(Callable<Survival> change) {
        work(ticket -> {
            Survival next = change.call();
            if (ticket == generation) store.save(next);
            return next;
        }, next -> {
            stopAnalysis();
            pending = null;
            session = next;
            render();
            resumeTurn();
        });
    }

    private void showBoard() {
        Chess c = session.board();
        if (pending != null) c = c.play(pending);
        long targets = 0;
        if (selected >= 0) for (Chess.Move m : c.legal())
            if (m.from() == selected) targets |= 1L << m.to();
        Chess.Move last = c == session.start() ? null : c.last;
        board.showPosition(c.board,selected,last == null ? -1 : last.from(),last == null ? -1 : last.to(),
                targets,session.recommendation());
    }

    private void render() {
        Survival s = session;
        long remaining = slideEnd - android.os.SystemClock.uptimeMillis();
        if (s.phase() == Survival.Phase.REVIEW && remaining > 0) {
            board.postDelayed(() -> { if (session == s) showBoard(); }, remaining);
        } else showBoard();
        progress.setText(getString(R.string.progress, s.streak(), s.target()));
        more.setText("");
        action.setVisibility(View.GONE);
        Evaluation.Grade grade = pending == null ? s.grade() : null;
        feedback.setText(grade == null ? "" : String.format(Locale.getDefault(),
                "%s   ·   %s   ·   %.1f%%",s.attempted(),grade,s.accuracy()));
        feedback.setTextColor(grade == null ? INK : grade.color);
        feedback.setContentDescription(grade == null ? null : feedback.getText() + " accuracy");
        screen.icon(feedback, grade == null ? null : grade.symbol,feedback.getCurrentTextColor());
        switch (s.phase()) {
            case PLAYER -> status.setText(getString(
                    s.board().check(s.board().white) ? R.string.check : R.string.turn,
                    getString(s.board().white ? R.string.white : R.string.black)));
            case OPPONENT -> status.setText(R.string.maia_thinking);
            case REVIEW -> {
                status.setText(R.string.attempt_ended);
                more.setText(getString(R.string.recommendation, s.board().san(s.recommendation())));
                button("Restart","restart_alt",() -> update(s::restart));
            }
            case COMPLETE -> {
                status.setText(R.string.complete);
                more.setText(s.outcome());
                screen.icon(more,"task_alt",GREEN);
                work(ticket -> store.pending(), n -> {
                    if (n > 0) button("Next position",null,this::start);
                    else button("Home",null,() -> home(""));
                });
            }
        }
    }
}
