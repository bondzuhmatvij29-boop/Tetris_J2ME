import javax.microedition.midlet.MIDlet;
import javax.microedition.lcdui.*;
import java.util.Random;

public class TetrisGame extends MIDlet {

    private TetrisCanvas canvas;

    public void startApp() {
        if (canvas == null) {
            canvas = new TetrisCanvas();
            Display.getDisplay(this).setCurrent(canvas);
        }
        canvas.resume();
    }

    public void pauseApp() {
        if (canvas != null) canvas.pause();
    }

    public void destroyApp(boolean unconditional) {
        if (canvas != null) canvas.stop();
    }

    static class TetrisCanvas extends Canvas implements Runnable {
        static final int COLS = 10, ROWS = 20;
        static final int[][][] BASE = {
            {{0,1},{1,1},{2,1},{3,1}},
            {{0,0},{0,1},{1,1},{2,1}},
            {{2,0},{0,1},{1,1},{2,1}},
            {{0,0},{1,0},{0,1},{1,1}},
            {{1,0},{2,0},{0,1},{1,1}},
            {{1,0},{0,1},{1,1},{2,1}},
            {{0,0},{1,0},{1,1},{2,1}}
        };
        static final int[] SIZE = {4, 3, 3, 2, 3, 3, 3};
        static final int[] COLOR = {0x00E5FF, 0x3060FF, 0xFF9020, 0xFFE020, 0x40E040, 0xB040FF, 0xFF3040};
        static final int[] POINTS = {0, 100, 300, 500, 800};

        private final Random rnd = new Random();
        private final int[][] board = new int[ROWS][COLS];
        private int w, h, cell, ox, oy;
        private int type, rot, cx, cy, next;
        private int score, lines, level;
        private boolean gameOver, paused, running;
        private long lastDrop;
        private int sx, sy, lastX;
        private boolean moved;
        private Thread thread;

        TetrisCanvas() {
            setFullScreenMode(true);
            layout(getWidth(), getHeight());
            next = Math.abs(rnd.nextInt()) % 7;
            newGame();
        }

        protected void sizeChanged(int nw, int nh) {
            layout(nw, nh);
        }

        private void layout(int nw, int nh) {
            w = nw;
            h = nh;
            cell = Math.min((h - 4) / ROWS, (w * 2 / 3) / COLS);
            if (cell < 4) cell = 4;
            ox = 2;
            oy = (h - cell * ROWS) / 2;
        }

        void resume() {
            if (running) return;
            running = true;
            lastDrop = System.currentTimeMillis();
            thread = new Thread(this);
            thread.start();
        }

        void pause() {
            paused = true;
        }

        void stop() {
            running = false;
        }

        private synchronized void newGame() {
            for (int y = 0; y < ROWS; y++)
                for (int x = 0; x < COLS; x++) board[y][x] = 0;
            score = 0;
            lines = 0;
            level = 1;
            gameOver = false;
            paused = false;
            spawn();
            lastDrop = System.currentTimeMillis();
        }

        private int[][] cells(int t, int r) {
            int n = SIZE[t];
            int[][] c = new int[4][2];
            for (int i = 0; i < 4; i++) {
                int x = BASE[t][i][0], y = BASE[t][i][1];
                for (int k = 0; k < r; k++) {
                    int nx = n - 1 - y;
                    int ny = x;
                    x = nx;
                    y = ny;
                }
                c[i][0] = x;
                c[i][1] = y;
            }
            return c;
        }

        private boolean fits(int t, int r, int px, int py) {
            int[][] c = cells(t, r);
            for (int i = 0; i < 4; i++) {
                int x = px + c[i][0], y = py + c[i][1];
                if (x < 0 || x >= COLS || y >= ROWS) return false;
                if (y >= 0 && board[y][x] != 0) return false;
            }
            return true;
        }

        private void spawn() {
            type = next;
            next = Math.abs(rnd.nextInt()) % 7;
            rot = 0;
            cx = (COLS - SIZE[type]) / 2;
            cy = 0;
            if (!fits(type, rot, cx, cy)) gameOver = true;
        }

        private void lockPiece() {
            int[][] c = cells(type, rot);
            for (int i = 0; i < 4; i++) {
                int x = cx + c[i][0], y = cy + c[i][1];
                if (y >= 0 && y < ROWS) board[y][x] = type + 1;
            }
            clearLines();
            spawn();
        }

        private void clearLines() {
            int cleared = 0;
            for (int r = ROWS - 1; r >= 0; r--) {
                boolean full = true;
                for (int x = 0; x < COLS; x++) {
                    if (board[r][x] == 0) {
                        full = false;
                        break;
                    }
                }
                if (full) {
                    for (int y = r; y > 0; y--)
                        for (int x = 0; x < COLS; x++) board[y][x] = board[y - 1][x];
                    for (int x = 0; x < COLS; x++) board[0][x] = 0;
                    cleared++;
                    r++;
                }
            }
            if (cleared > 0) {
                score += POINTS[cleared] * level;
                lines += cleared;
                level = lines / 10 + 1;
            }
        }

        private void step() {
            if (fits(type, rot, cx, cy + 1)) cy++;
            else lockPiece();
        }

        private void hardDrop() {
            int d = 0;
            while (fits(type, rot, cx, cy + 1)) {
                cy++;
                d++;
            }
            score += d;
            lockPiece();
            lastDrop = System.currentTimeMillis();
        }

        private void tryMove(int dx) {
            if (fits(type, rot, cx + dx, cy)) cx += dx;
        }

        private void rotate() {
            int nr = (rot + 1) % 4;
            int[] kicks = {0, -1, 1, -2, 2};
            for (int i = 0; i < kicks.length; i++) {
                if (fits(type, nr, cx + kicks[i], cy)) {
                    rot = nr;
                    cx += kicks[i];
                    return;
                }
            }
        }

        private int delay() {
            return Math.max(90, 600 - (level - 1) * 50);
        }

        public void run() {
            while (running) {
                long now = System.currentTimeMillis();
                synchronized (this) {
                    if (!gameOver && !paused && now - lastDrop >= delay()) {
                        step();
                        lastDrop = now;
                    }
                }
                repaint();
                serviceRepaints();
                try {
                    Thread.sleep(30);
                } catch (InterruptedException e) {
                }
            }
        }

        private void drawCell(Graphics g, int x, int y, int s, int color) {
            g.setColor(color);
            g.fillRect(x + 1, y + 1, s - 1, s - 1);
        }

        protected synchronized void paint(Graphics g) {
            g.setColor(0x101820);
            g.fillRect(0, 0, w, h);

            g.setColor(0x2A3A4A);
            g.drawRect(ox - 1, oy - 1, COLS * cell + 1, ROWS * cell + 1);

            for (int y = 0; y < ROWS; y++)
                for (int x = 0; x < COLS; x++)
                    if (board[y][x] != 0)
                        drawCell(g, ox + x * cell, oy + y * cell, cell, COLOR[board[y][x] - 1]);

            if (!gameOver) {
                int[][] c = cells(type, rot);
                for (int i = 0; i < 4; i++) {
                    int y = cy + c[i][1];
                    if (y >= 0) drawCell(g, ox + (cx + c[i][0]) * cell, oy + y * cell, cell, COLOR[type]);
                }
            }

            Font f = Font.getFont(Font.FACE_PROPORTIONAL, Font.STYLE_BOLD, Font.SIZE_SMALL);
            g.setFont(f);
            int fh = f.getHeight();
            int px = ox + COLS * cell + 6;
            int ty = oy;

            g.setColor(0xFFFFFF);
            g.drawString("NEXT", px, ty, Graphics.TOP | Graphics.LEFT);
            ty += fh + 2;
            int s = Math.max(4, cell * 3 / 4);
            int[][] nc = cells(next, 0);
            for (int i = 0; i < 4; i++)
                drawCell(g, px + nc[i][0] * s, ty + nc[i][1] * s, s, COLOR[next]);
            ty += s * 4 + 8;

            g.setColor(0xFFFFFF);
            g.drawString("SCORE", px, ty, Graphics.TOP | Graphics.LEFT);
            ty += fh;
            g.setColor(0xFFD000);
            g.drawString("" + score, px, ty, Graphics.TOP | Graphics.LEFT);
            ty += fh + 6;
            g.setColor(0xFFFFFF);
            g.drawString("LINES", px, ty, Graphics.TOP | Graphics.LEFT);
            ty += fh;
            g.setColor(0xFFD000);
            g.drawString("" + lines, px, ty, Graphics.TOP | Graphics.LEFT);
            ty += fh + 6;
            g.setColor(0xFFFFFF);
            g.drawString("LEVEL", px, ty, Graphics.TOP | Graphics.LEFT);
            ty += fh;
            g.setColor(0xFFD000);
            g.drawString("" + level, px, ty, Graphics.TOP | Graphics.LEFT);

            int mx = ox + COLS * cell / 2;
            int my = oy + ROWS * cell / 2;
            if (gameOver) {
                g.setColor(0xFF4040);
                g.drawString("GAME OVER", mx, my - fh, Graphics.TOP | Graphics.HCENTER);
                g.setColor(0xFFFFFF);
                g.drawString("Tap / OK", mx, my, Graphics.TOP | Graphics.HCENTER);
            } else if (paused) {
                g.setColor(0xFFFFFF);
                g.drawString("PAUSE", mx, my - fh / 2, Graphics.TOP | Graphics.HCENTER);
            }
        }

        protected void keyPressed(int k) {
            handle(k);
        }

        protected void keyRepeated(int k) {
            handle(k);
        }

        private synchronized void handle(int k) {
            int a = 0;
            try {
                a = getGameAction(k);
            } catch (IllegalArgumentException e) {
            }
            if (paused) {
                paused = false;
                lastDrop = System.currentTimeMillis();
                return;
            }
            if (gameOver) {
                if (a == FIRE || k == KEY_NUM5) newGame();
                return;
            }
            if (a == LEFT || k == KEY_NUM4) tryMove(-1);
            else if (a == RIGHT || k == KEY_NUM6) tryMove(1);
            else if (a == UP || k == KEY_NUM2) rotate();
            else if (a == DOWN || k == KEY_NUM8) {
                step();
                score++;
                lastDrop = System.currentTimeMillis();
            } else if (a == FIRE || k == KEY_NUM5) hardDrop();
        }

        protected synchronized void pointerPressed(int x, int y) {
            if (paused) {
                paused = false;
                lastDrop = System.currentTimeMillis();
            }
            if (gameOver) {
                newGame();
                return;
            }
            sx = x;
            sy = y;
            lastX = x;
            moved = false;
        }

        protected synchronized void pointerDragged(int x, int y) {
            if (gameOver) return;
            while (x - lastX >= cell) {
                tryMove(1);
                lastX += cell;
                moved = true;
            }
            while (lastX - x >= cell) {
                tryMove(-1);
                lastX -= cell;
                moved = true;
            }
        }

        protected synchronized void pointerReleased(int x, int y) {
            if (gameOver || moved) return;
            if (y - sy > cell * 3) hardDrop();
            else if (Math.abs(x - sx) < cell && Math.abs(y - sy) < cell) rotate();
        }
    }
}
