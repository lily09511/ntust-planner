package tw.ntust.planner;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 把整週課表畫成一張圖，放進桌面小工具。 */
final class Renderer {
    private static final String DAYS = "MTWRFSU";
    private static final String[] DAY_NAMES = {"一", "二", "三", "四", "五", "六", "日"};
    private static final String[] PERIODS = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "A", "B", "C", "D"};
    // 表定上課時間（跟網站一樣）
    private static final String[] TIMES = {"08:10", "09:10", "10:20", "11:20", "12:20", "13:20", "14:20",
            "15:30", "16:30", "17:30", "18:25", "19:20", "20:15", "21:10"};
    private static final String[] ENDS = {"09:00", "10:00", "11:10", "12:10", "13:10", "14:10", "15:10",
            "16:20", "17:20", "18:20", "19:15", "20:10", "21:05", "22:00"};
    // 跟網站課表的 c0～c7 顏色一樣
    private static final int[] COLORS = {
            0xFF0B5D63, 0xFF2F5FB3, 0xFF7A3E8E, 0xFFB4532A,
            0xFF5F7A1E, 0xFF3D4F63, 0xFFB03A5B, 0xFF9A6B00};

    private final float d; // 1dp 幾個像素
    private final boolean dark;
    private final float fs; // 使用者選的字體大小倍數
    private final int bg, ink, mute, line, soft, acc;

    Renderer(float density, boolean dark, float fontScale) {
        this.d = density;
        this.fs = fontScale;
        this.dark = dark;
        bg = dark ? 0xFF0D1416 : 0xFFFFFFFF;
        ink = dark ? 0xFFE7ECEC : 0xFF14161A;
        mute = dark ? 0xFF9AA6A8 : 0xFF5B636A;
        line = dark ? 0xFF24302F : 0xFFDFE3E6;
        soft = dark ? 0xFF142022 : 0xFFF2F5F5;
        acc = dark ? 0xFF5FC3C9 : 0xFF0B5D63;
    }

    private static final class Run {
        String name, room; int color, day, from, len, slot, slots;
    }

    /** 畫課表。data 為 null 時只畫提示文字 msg。 */
    Bitmap draw(int wDp, int hDp, JSONObject data, String msg, long fetchedAt, List<Todos.Item> todos, int mood) {
        float scale = Math.min(d, Math.min(1080f / wDp, 1600f / hDp));
        int W = Math.round(wDp * scale), H = Math.round(hDp * scale);
        float u = scale; // 這張圖上 1dp 的像素
        Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(bg);
        cv.drawRoundRect(new RectF(0, 0, W, H), 16 * u, 16 * u, p);

        TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);

        if (data == null) {
            tp.setColor(ink);
            tp.setTextSize(14 * u);
            drawCentered(cv, tp, "台科課表", W / 2f, H / 2f - 14 * u, W - 32 * u, 1);
            tp.setColor(mute);
            tp.setTextSize(12 * u);
            drawCentered(cv, tp, msg == null ? "點一下設定暱稱" : msg, W / 2f, H / 2f + 6 * u, W - 32 * u, 4);
            return bmp;
        }

        // 整理資料：每門課每天連續的節次合併成一塊
        List<Run> runs = new ArrayList<>();
        boolean[] dayUsed = new boolean[7];
        int maxP = 9; // 至少顯示到第 10 節
        int[][] count = new int[7][PERIODS.length];
        JSONArray items = data.optJSONArray("items");
        if (items == null) items = new JSONArray();
        for (int i = 0; i < items.length(); i++) {
            JSONObject it = items.optJSONObject(i);
            if (it == null) continue;
            boolean[][] on = new boolean[7][PERIODS.length];
            JSONArray ks = it.optJSONArray("k");
            if (ks == null) continue;
            for (int j = 0; j < ks.length(); j++) {
                String k = ks.optString(j, "");
                if (k.length() < 2) continue;
                int di = DAYS.indexOf(k.charAt(0));
                // 網站送來的是「星期字母＋節次索引」：0 = 第 1 節……9 = 第 10 節，10～13 = A～D
                int pi;
                try { pi = Integer.parseInt(k.substring(1)); } catch (NumberFormatException e) { pi = indexOf(PERIODS, k.substring(1)); }
                if (pi >= PERIODS.length) pi = -1;
                if (di < 0 || pi < 0) continue;
                on[di][pi] = true;
            }
            int col = colorOf(it);
            for (int di = 0; di < 7; di++) {
                for (int pi = 0; pi < PERIODS.length; pi++) {
                    if (!on[di][pi]) continue;
                    int len = 1;
                    while (pi + len < PERIODS.length && on[di][pi + len]) len++;
                    Run r = new Run();
                    r.name = it.optString("n", "");
                    r.room = it.optString("r", "");
                    r.color = col; r.day = di; r.from = pi; r.len = len;
                    runs.add(r);
                    dayUsed[di] = true;
                    maxP = Math.max(maxP, pi + len - 1);
                    for (int q = pi; q < pi + len; q++) count[di][q]++;
                    pi += len - 1;
                }
            }
        }
        // 同一格有兩門以上（衝堂）時並排
        Map<String, Integer> taken = new HashMap<>();
        for (Run r : runs) {
            int n = 1;
            for (int q = r.from; q < r.from + r.len; q++) n = Math.max(n, count[r.day][q]);
            int slot = 0;
            while (true) {
                boolean free = true;
                for (int q = r.from; q < r.from + r.len; q++)
                    if (taken.containsKey(r.day + ":" + q + ":" + slot)) { free = false; break; }
                if (free) break;
                slot++;
            }
            for (int q = r.from; q < r.from + r.len; q++) taken.put(r.day + ":" + q + ":" + slot, 1);
            r.slot = slot; r.slots = Math.max(n, slot + 1);
        }

        List<Integer> days = new ArrayList<>();
        for (int i = 0; i < 5; i++) days.add(i);
        if (dayUsed[5] || dayUsed[6]) days.add(5);
        if (dayUsed[6]) days.add(6);
        int rows = maxP + 1;

        // 版面
        float pad = 6 * u, top = 30 * u * Math.max(1f, fs * 0.9f), foot = 14 * u * Math.max(1f, fs * 0.9f);
        // 下方待辦：依小工具高度決定列幾項（最多 5 項）
        TextPaint td = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        td.setTextSize(11 * u * fs);
        float tdLine = td.getFontSpacing() * 1.15f;
        int tdN = todos == null ? 0 : Math.min(todos.size(), Math.min(5, (int) ((H * 0.3f) / tdLine)));
        float catSz = 44 * u * Math.min(fs, 1.2f);
        float listH = Math.max(tdN > 0 ? tdN * tdLine + 6 * u : 0, catSz + 6 * u);
        TextPaint tm = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        tm.setTextSize(7.5f * u * fs);
        float left = 16 * u * fs;
        float gx = pad + left, gy = pad + top;
        float cw = (W - gx - pad) / days.size();
        float rh = (H - gy - pad - foot - listH) / rows;

        int today = todayIndex();

        // 星期列，下面寫這週的日期
        Calendar mon = Calendar.getInstance();
        mon.add(Calendar.DAY_OF_MONTH, -todayIndex()); // 這週一（週日算這週最後一天）
        TextPaint dp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        dp.setTextSize(8.5f * u * fs);
        dp.setTextAlign(Paint.Align.CENTER);
        tp.setTextSize(11 * u * fs);
        tp.setTextAlign(Paint.Align.CENTER);
        tp.setFakeBoldText(true);
        for (int c = 0; c < days.size(); c++) {
            int di = days.get(c);
            float cx = gx + cw * c + cw / 2;
            boolean isToday = di == today;
            if (isToday) {
                p.setColor(acc);
                cv.drawRoundRect(new RectF(gx + cw * c + 2 * u, pad, gx + cw * (c + 1) - 2 * u, pad + top - 3 * u), 6 * u, 6 * u, p);
            }
            int fg = isToday ? (dark ? 0xFF04201F : Color.WHITE) : mute;
            tp.setColor(fg);
            dp.setColor(fg);
            float blockH = tp.getTextSize() + dp.getTextSize() + 2 * u;
            float y0 = pad + (top - 3 * u - blockH) / 2;
            cv.drawText(DAY_NAMES[di], cx, y0 + tp.getTextSize() * 0.9f, tp);
            Calendar dc = (Calendar) mon.clone();
            dc.add(Calendar.DAY_OF_MONTH, di);
            cv.drawText((dc.get(Calendar.MONTH) + 1) + "/" + dc.get(Calendar.DAY_OF_MONTH), cx, y0 + blockH - dp.getTextSize() * 0.1f, dp);
        }
        tp.setFakeBoldText(false);

        // 格線、節次
        tp.setTextSize(Math.min(10 * u * fs, rh * 0.5f));
        tm.setColor(mute);
        tm.setTextAlign(Paint.Align.CENTER);
        boolean showTime = false; // 上課時間改寫在課程格子裡
        tp.setColor(mute);
        for (int r = 0; r < rows; r++) {
            float y = gy + rh * r;
            if (r >= 10) { p.setColor(soft); cv.drawRect(gx, y, W - pad, y + rh, p); }
            p.setColor(line);
            p.setStrokeWidth(Math.max(1, u * 0.6f));
            cv.drawLine(gx, y, W - pad, y, p);
            if (showTime) {
                float h2 = tp.getTextSize() + tm.getTextSize() + u;
                float y0 = y + (rh - h2) / 2;
                cv.drawText(PERIODS[r], pad + left / 2, y0 + tp.getTextSize() * 0.85f, tp);
                cv.drawText(TIMES[r], pad + left / 2, y0 + h2 - tm.getTextSize() * 0.15f, tm);
            } else {
                cv.drawText(PERIODS[r], pad + left / 2, y + rh / 2 + tp.getTextSize() / 3, tp);
            }
        }
        cv.drawLine(gx, gy + rh * rows, W - pad, gy + rh * rows, p);
        tp.setTextAlign(Paint.Align.LEFT);

        // 課程方塊
        TextPaint name = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        name.setColor(Color.WHITE);
        name.setFakeBoldText(true);
        name.setTextSize(Math.min(11 * u * fs, Math.max(7 * u, cw / 4f)));
        TextPaint room = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        room.setColor(0xDDFFFFFF);
        room.setTextSize(name.getTextSize() * 0.82f);
        for (Run r : runs) {
            int c = days.indexOf(r.day);
            if (c < 0 || r.from >= rows) continue;
            float sw = cw / r.slots;
            float x0 = gx + cw * c + sw * r.slot + 1.5f * u, x1 = x0 + sw - 3 * u;
            float y0 = gy + rh * r.from + 1.5f * u, y1 = gy + rh * Math.min(rows, r.from + r.len) - 1.5f * u;
            p.setColor(r.color);
            cv.drawRoundRect(new RectF(x0, y0, x1, y1), 4 * u, 4 * u, p);
            float iw = x1 - x0 - 4 * u, ih = y1 - y0 - 4 * u;
            if (iw < 4 * u || ih < name.getTextSize()) continue;
            // 格子裡依序放：課名、上課時間（幾點到幾點）、教室，放不下就省略後面的
            String t0 = TIMES[r.from], t1 = ENDS[Math.min(rows, r.from + r.len) - 1];
            String time = t0 + "–" + t1;
            int tl = 1;
            if (room.measureText(time) > iw) { time = t0 + "–\n" + t1; tl = 2; } // 一行放不下就分兩行
            float sh = room.getFontSpacing(), lh = name.getFontSpacing();
            // 課名至少一行，剩下的高度先給時間、再給教室
            int left2 = (int) Math.max(0, (ih - lh) / sh);
            int timeLines = left2 >= tl ? tl : 0;
            int roomLines = (!r.room.isEmpty() && left2 - timeLines >= 1) ? 1 : 0;
            int nameLines = Math.max(1, (int) ((ih - (timeLines + roomLines) * sh) / lh));
            StaticLayout sl = layout(r.name, name, (int) iw, nameLines);
            cv.save();
            cv.translate(x0 + 2 * u, y0 + 2 * u);
            sl.draw(cv);
            float used = sl.getHeight();
            if (timeLines > 0 && used + timeLines * sh <= ih + 1) {
                cv.translate(0, used);
                StaticLayout tlay = layout(time, room, (int) iw, timeLines);
                tlay.draw(cv);
                used += tlay.getHeight();
                if (roomLines > 0 && used + sh <= ih + 1) {
                    cv.translate(0, tlay.getHeight());
                    layout(r.room, room, (int) iw, 1).draw(cv);
                }
            }
            cv.restore();
        }

        // 課表下方：最近的作業、考試
        drawCat(cv, W - pad - catSz, gy + rh * rows + 4 * u, catSz, mood);
        if (tdN == 0) {
            td.setColor(mute);
            String[] say = {"沒有待辦，貓咪吃飽飽", "", "", "", "好吃！謝謝你", "罐頭！超開心"};
            String t = mood < say.length ? say[mood] : "";
            if (!t.isEmpty()) cv.drawText(t, pad + 2 * u, gy + rh * rows + 6 * u + td.getTextSize(), td);
        }
        if (tdN > 0) {
            float y = gy + rh * rows + 6 * u;
            long now = System.currentTimeMillis();
            TextPaint rt = new TextPaint(td);
            rt.setTextAlign(Paint.Align.RIGHT);
            rt.setFakeBoldText(true);
            for (int i = 0; i < tdN; i++) {
                Todos.Item it = todos.get(i);
                long ms = it.due - now;
                String right = new SimpleDateFormat("M/d HH:mm", Locale.TAIWAN).format(it.due) + " 剩" + Todos.left(ms);
                rt.setColor(ms < 86400000L ? (dark ? 0xFFF5C26B : 0xFF8A5A00) : acc);
                float rw = rt.measureText(right);
                td.setColor(ink);
                String head = ("exam".equals(it.kind) ? "【考】" : "• ") + it.title + (it.course.isEmpty() ? "" : "（" + it.course + "）");
                float base = y + tdLine * i + td.getTextSize();
                cv.drawText(TextUtils.ellipsize(head, td, W - 2 * pad - rw - catSz - 12 * u, TextUtils.TruncateAt.END).toString(), pad + 2 * u, base, td);
                cv.drawText(right, W - pad - catSz - 6 * u, base, rt);
            }
        }

        // 底部：學期和更新時間
        tp.setTextSize(9 * u * Math.min(fs, 1.2f));
        tp.setColor(mute);
        String sem = data.optString("sem", "");
        String when = fetchedAt > 0 ? new SimpleDateFormat("M/d HH:mm", Locale.TAIWAN).format(fetchedAt) + " 更新" : "";
        String info = (sem.isEmpty() ? "" : sem + " · ") + data.optString("name", "") + (when.isEmpty() ? "" : " · " + when);
        if (msg != null) info = msg;
        cv.drawText(TextUtils.ellipsize(info, tp, W - 2 * pad, TextUtils.TruncateAt.END).toString(),
                pad + 2 * u, H - pad - 3 * u, tp);
        if (runs.isEmpty()) {
            tp.setTextSize(12 * u);
            tp.setColor(mute);
            drawCentered(cv, tp, "課表是空的，到網站排課後會出現在這裡", W / 2f, gy + rh * rows / 2, W - 40 * u, 3);
        }
        return bmp;
    }

    private static int todayIndex() {
        int w = Calendar.getInstance().get(Calendar.DAY_OF_WEEK); // 1=日
        return w == Calendar.SUNDAY ? 6 : w - 2;
    }

    private static int colorOf(JSONObject it) {
        Object c = it.opt("c");
        if (c instanceof String && ((String) c).startsWith("#")) {
            try { return Color.parseColor((String) c); } catch (Exception ignored) { }
        }
        int i = it.optInt("c", 0);
        return COLORS[Math.floorMod(i, COLORS.length)];
    }

    private static int indexOf(String[] a, String s) {
        for (int i = 0; i < a.length; i++) if (a[i].equals(s)) return i;
        return -1;
    }

    private static StaticLayout layout(String s, TextPaint tp, int w, int lines) {
        return StaticLayout.Builder.obtain(s, 0, s.length(), tp, Math.max(1, w))
                .setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END)
                .setIncludePad(false).setAlignment(Layout.Alignment.ALIGN_NORMAL).build();
    }

    private static void drawCentered(Canvas cv, TextPaint tp, String s, float cx, float y, float w, int lines) {
        StaticLayout sl = StaticLayout.Builder.obtain(s, 0, s.length(), tp, (int) Math.max(1, w))
                .setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END)
                .setAlignment(Layout.Alignment.ALIGN_CENTER).build();
        cv.save();
        cv.translate(cx - w / 2, y);
        sl.draw(cv);
        cv.restore();
    }

    /** 畫小貓咪，s 是邊長；心情見 Todos.catMood */
    /** 小工具的貓咪圖（res/drawable-nodpi/cat_*.png），由 TimetableWidget 設定 */
    static android.content.res.Resources res;
    private static final int[] CAT_IMG = {R.drawable.cat_walk2, R.drawable.cat_beg, R.drawable.cat_panic, R.drawable.cat_faint, R.drawable.cat_eat, R.drawable.cat_joy};

    private static void drawCat(Canvas cv, float x, float y, float s, int mood) {
        if (res != null) {
            try {
                Bitmap b = android.graphics.BitmapFactory.decodeResource(res, CAT_IMG[Math.max(0, Math.min(5, mood))]);
                if (b != null) {
                    float k = Math.min(s / b.getWidth(), s / b.getHeight());
                    float w = b.getWidth() * k, h = b.getHeight() * k;
                    Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                    if (mood == 3) { // 餓扁：顏色淡一點
                        android.graphics.ColorMatrix cm = new android.graphics.ColorMatrix();
                        cm.setSaturation(0.6f);
                        bp.setColorFilter(new android.graphics.ColorMatrixColorFilter(cm));
                    }
                    cv.drawBitmap(b, null, new RectF(x + (s - w) / 2, y + s - h, x + (s + w) / 2, y + s), bp);
                    if (mood == 2) {
                        Paint fx = new Paint(Paint.ANTI_ALIAS_FLAG);
                        fx.setColor(0xFFE5484D); fx.setFakeBoldText(true); fx.setTextSize(s * 0.28f);
                        cv.drawText("!!", x + s * 0.78f, y + s * 0.25f, fx);
                    }
                    return;
                }
            } catch (Exception ignored) { }
        }
        float k = s / 132f;
        cv.save();
        cv.translate(x, y);
        cv.scale(k, k * 0.9f);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        // 碗
        p.setColor(0xFFC9A27E);
        android.graphics.Path bowl = new android.graphics.Path();
        bowl.moveTo(92, 120); bowl.lineTo(128, 120); bowl.lineTo(124, 132); bowl.lineTo(96, 132); bowl.close();
        cv.drawPath(bowl, p);
        if (mood == 0 || mood >= 4) { p.setColor(mood == 5 ? 0xFF9DB4C8 : 0xFFF2B880); cv.drawRect(98, 112, 122, 120, p); }
        if (mood == 3) cv.scale(1f, 0.95f, 66, 132);
        // 身體、耳朵、頭
        p.setColor(0xFFF6B26B);
        cv.drawOval(new RectF(36, mood == 3 ? 98 : 90, 96, 132), p);
        android.graphics.Path ear = new android.graphics.Path();
        ear.moveTo(36, 46); ear.lineTo(40, 18); ear.lineTo(60, 34); ear.close();
        ear.moveTo(98, 46); ear.lineTo(94, 18); ear.lineTo(74, 34); ear.close();
        cv.drawPath(ear, p);
        p.setColor(0xFFF9C282);
        cv.drawOval(new RectF(32, 34, 102, 92), p);
        // 臉頰
        p.setColor(0x88F7A8A8);
        cv.drawOval(new RectF(38, 70, 50, 77), p);
        cv.drawOval(new RectF(84, 70, 96, 77), p);
        // 眼睛
        Paint ln = new Paint(Paint.ANTI_ALIAS_FLAG);
        ln.setColor(0xFF3B2F2F); ln.setStyle(Paint.Style.STROKE); ln.setStrokeWidth(4); ln.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(0xFF3B2F2F);
        if (mood == 0 || mood >= 4) {
            float h = mood == 5 ? 9 : 6;
            cv.drawArc(new RectF(46, 58 - h + 6, 62, 58 + h + 6), 180, 180, false, ln);
            cv.drawArc(new RectF(72, 58 - h + 6, 88, 58 + h + 6), 180, 180, false, ln);
        } else if (mood == 3) {
            cv.drawLine(47, 60, 59, 64, ln); cv.drawLine(47, 67, 59, 64, ln);
            cv.drawLine(87, 60, 75, 64, ln); cv.drawLine(87, 67, 75, 64, ln);
        } else {
            float r = mood == 2 ? 8 : 6.5f;
            cv.drawCircle(54, 62, r, p); cv.drawCircle(80, 62, r, p);
            Paint w = new Paint(Paint.ANTI_ALIAS_FLAG); w.setColor(0xFFFFFFFF);
            cv.drawCircle(56.5f, 59, 2.4f, w); cv.drawCircle(82.5f, 59, 2.4f, w);
        }
        // 鼻子、嘴巴
        p.setColor(0xFFE98A9A);
        android.graphics.Path nose = new android.graphics.Path();
        nose.moveTo(63, 69); nose.lineTo(71, 69); nose.lineTo(67, 73); nose.close();
        cv.drawPath(nose, p);
        ln.setStrokeWidth(3);
        if (mood == 2 || mood == 5) { p.setColor(0xFF7A2E3A); cv.drawOval(new RectF(61, 74, 73, mood == 5 ? 86 : 84), p); }
        else if (mood == 0 || mood == 4) { cv.drawArc(new RectF(60, 70, 67, 77), 0, 180, false, ln); cv.drawArc(new RectF(67, 70, 74, 77), 0, 180, false, ln); }
        else cv.drawLine(61, 78, 73, 78, ln);
        // 心情符號
        Paint fx = new Paint(Paint.ANTI_ALIAS_FLAG);
        fx.setTextSize(24); fx.setFakeBoldText(true);
        if (mood == 2) { fx.setColor(0xFFE5484D); cv.drawText("!!", 102, 34, fx); fx.setColor(0xFF6CB4EE); cv.drawCircle(100, 44, 4, fx); }
        else if (mood == 3) { fx.setColor(0xFF6CB4EE); cv.drawCircle(52, 80, 3.5f, fx); }
        else if (mood == 1) { fx.setColor(0xFF6CB4EE); cv.drawCircle(100, 40, 4, fx); }
        else if (mood >= 4) { fx.setColor(0xFFE5484D); cv.drawText("♥", 100, 34, fx); if (mood == 5) { cv.drawText("♥", 10, 40, fx); fx.setColor(0xFFF5B301); cv.drawText("✦", 108, 60, fx); } }
        cv.restore();
    }
}
