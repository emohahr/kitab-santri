package id.pontrennurulhidayah.kitabsantri;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.widget.OverScroller;
import java.util.ArrayList;
import java.util.List;

/* loaded from: classes.dex */
public class MushafView extends View {
    Typeface arabFont;
    float arabSp;
    String bab;
    float downX;
    float downY;
    boolean dragging;
    String judul;
    float lastY;
    List<String[]> lines;
    Paint p;
    List<Page> pages;
    List<Seg> segs = new ArrayList();
    Bitmap bgCache;
    boolean lastBab;
    boolean pendingAdvance;
    int enteredBabIdx = -1;
    public interface OnBabEntered { void run(int babIdx); }
    public OnBabEntered onBabEntered;
    static class Seg { String bab; int babIdx; List<String[]> lines; }
    static class Page { Seg seg; int idx; List<String[]> lines; int startOffset; }
    Typeface sansFont;
    float scrollY;
    OverScroller scroller;
    VelocityTracker vt;
    public Runnable onNextBab;
    boolean night; int restoreOffset; int lastPageIdx=-1;
    public interface OnPageOffset { void run(int babIdx,int offset); }
    public OnPageOffset onPageOffset;
    public void setNight(boolean v){ night=v; bgCache=null; invalidate(); }
    public void setRestoreOffset(int v){ restoreOffset=v; }

    public MushafView(Context context) {
        super(context);
        this.judul = "";
        this.bab = "";
        this.lines = new ArrayList();
        this.pages = null;
        this.arabSp = 26.0f;
        this.p = new Paint(1);
        this.scrollY = 0.0f;
        this.dragging = false;
        this.scroller = new OverScroller(context, new DecelerateInterpolator(1.5f));
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    public void setData(String str, String str2, List<String[]> list, Typeface typeface, Typeface typeface2, int i, int babIdx) {
        this.judul = str;
        this.bab = str2;
        this.lines = list;
        this.arabFont = typeface;
        this.sansFont = typeface2;
        this.arabSp = i;
        this.pages = null;
        this.segs = new ArrayList();
        Seg seg = new Seg(); seg.bab = str2; seg.babIdx = babIdx; seg.lines = list;
        this.segs.add(seg);
        this.enteredBabIdx = babIdx;
        this.lastBab = false;
        this.pendingAdvance = false;
        this.scrollY = 0.0f;
        this.scroller.forceFinished(true);
        invalidate();
    }

    // Bab berikutnya ditempel sebagai halaman lanjutan dalam scroll yang sama,
    // jadi perpindahan bab mulus seperti pindah halaman biasa, tanpa layar baru.
    public void appendBab(String babJudul, List<String[]> babLines, int babIdx) {
        for (Seg seg : this.segs) if (seg.babIdx == babIdx) return;
        Seg seg = new Seg(); seg.bab = babJudul; seg.babIdx = babIdx; seg.lines = babLines;
        this.segs.add(seg);
        if (this.pages != null && getWidth() > 0 && getHeight() > 0) {
            int firstNew = this.pages.size();
            paginateSeg(seg);
            if (this.pendingAdvance) {
                this.pendingAdvance = false;
                int target = (int) (firstNew * pageStep());
                this.scroller.startScroll(0, (int) this.scrollY, 0, target - (int) this.scrollY, 420);
            }
        }
        invalidate();
    }

    public void setLastBab(boolean v) { this.lastBab = v; }

    void checkEntered() {
        if (this.pages == null || this.pages.isEmpty() || pageStep() <= 0) return;
        int idx = Math.max(0, Math.min(this.pages.size() - 1, Math.round(this.scrollY / pageStep())));
        Page pg = this.pages.get(idx);
        int b = pg.seg.babIdx;
        if (idx != this.lastPageIdx) {
            this.lastPageIdx = idx;
            int total = 0; for (Page q : this.pages) if (q.seg == pg.seg) total++;
            String desc = "Halaman " + (pg.idx + 1) + " dari " + total;
            setContentDescription(desc);
            announceForAccessibility(desc);
            if (this.onPageOffset != null) this.onPageOffset.run(b, pg.startOffset);
        }
        if (b != this.enteredBabIdx) {
            this.enteredBabIdx = b;
            if (this.onBabEntered != null) this.onBabEntered.run(b);
        }
    }

    float dp(float f) {
        return f * getResources().getDisplayMetrics().density;
    }

    float sp(float f) {
        return f * getResources().getDisplayMetrics().scaledDensity;
    }

    // Parameter preview perbaikan yang disetujui: font 62px dan jarak
    // baris 126px pada lebar 1080, diskalakan proporsional ke lebar layar.
    // Ukuran di Pengaturan (default 24) hanya faktor skala relatif.
    float arabPx() {
        float base = getWidth() > 0 ? getWidth() * 62.0f / 1080.0f : sp(24.0f);
        return base * (this.arabSp / 24.0f);
    }

    float gap() {
        return dp(18.0f);
    }

    float pageStep() {
        return getHeight() + gap();
    }

    float maxScroll() {
        List<Page> list = this.pages;
        if (list == null || list.isEmpty()) {
            return 0.0f;
        }
        return (this.pages.size() - 1) * pageStep();
    }

    @Override // android.view.View
    protected void onSizeChanged(int i, int i2, int i3, int i4) {
        super.onSizeChanged(i, i2, i3, i4);
        this.pages = null;
    }

    @Override // android.view.View
    public boolean onTouchEvent(MotionEvent motionEvent) {
        if (this.pages == null) {
            paginate();
        }
        float f = 0.0f;
        switch (motionEvent.getActionMasked()) {
            case 0:
                this.pendingAdvance = false;
                this.scroller.forceFinished(true);
                float y = motionEvent.getY();
                this.downY = y;
                this.lastY = y;
                this.downX = motionEvent.getX();
                this.dragging = false;
                VelocityTracker velocityTracker = this.vt;
                if (velocityTracker != null) {
                    velocityTracker.recycle();
                }
                VelocityTracker obtain = VelocityTracker.obtain();
                this.vt = obtain;
                obtain.addMovement(motionEvent);
                return true;
            case 1:
            case 3:
                VelocityTracker velocityTracker2 = this.vt;
                if (velocityTracker2 != null) {
                    velocityTracker2.computeCurrentVelocity(1000);
                    f = this.vt.getYVelocity();
                    this.vt.recycle();
                    this.vt = null;
                }
                snap(f);
                return true;
            case 2:
                VelocityTracker velocityTracker3 = this.vt;
                if (velocityTracker3 != null) {
                    velocityTracker3.addMovement(motionEvent);
                }
                float y2 = motionEvent.getY() - this.lastY;
                this.lastY = motionEvent.getY();
                if (Math.abs(motionEvent.getY() - this.downY) > dp(6.0f)) {
                    this.dragging = true;
                }
                if (this.dragging) {
                    this.scrollY -= y2;
                    float maxScroll = maxScroll();
                    float f2 = this.scrollY;
                    if (f2 < 0.0f) {
                        this.scrollY = f2 * 0.35f;
                    }
                    float f3 = this.scrollY;
                    if (f3 > maxScroll) {
                        this.scrollY = maxScroll + ((f3 - maxScroll) * 0.35f);
                    }
                    invalidate();
                    checkEntered();
                }
                return true;
            default:
                return super.onTouchEvent(motionEvent);
        }
    }

    void snap(float f) {
        float pageStep = pageStep();
        if (pageStep <= 0.0f || this.pages == null || this.pages.isEmpty()) {
            return;
        }
        float maxS = maxScroll();
        // Di halaman terakhir yang sudah termuat: kalau bab berikutnya belum
        // selesai dimuat di latar, minta muat dan lanjut mulus begitu siap.
        // Kalau memang bab terakhir, kembali halus ke halaman itu.
        if (this.scrollY >= maxS - dp(2.0f) && (this.scrollY > maxS + dp(40.0f) || f < -dp(450.0f))) {
            if (!this.lastBab) this.pendingAdvance = true;
            if (this.onNextBab != null) this.onNextBab.run();
            int dy = (int) maxS - (int) this.scrollY;
            if (dy != 0) this.scroller.startScroll(0, (int) this.scrollY, 0, dy, 300);
            invalidate();
            return;
        }
        int round = Math.round(this.scrollY / pageStep);
        float dp = dp(450.0f);
        if (f < (-dp)) {
            round = ((int) Math.floor(this.scrollY / pageStep)) + 1;
        } else if (f > dp) {
            round = ((int) Math.ceil(this.scrollY / pageStep)) - 1;
        }
        round = Math.max(0, Math.min(this.pages.size() - 1, round));
        int i = (int) (round * pageStep);
        int i2 = i - ((int) this.scrollY);
        if (i2 == 0) {
            this.scrollY = i;
            invalidate();
        } else {
            this.scroller.startScroll(0, (int) this.scrollY, 0, i2, (int) Math.min(450.0f, Math.max(200.0f, Math.abs(i2) * 0.45f)));
            invalidate();
        }
        checkEntered();
    }

    @Override // android.view.View
    public void computeScroll() {
        if (this.scroller.computeScrollOffset()) {
            this.scrollY = this.scroller.getCurrY();
            checkEntered();
            postInvalidateOnAnimation();
        }
    }

    // Paginasi baris pakai StaticLayout + TextPaint: pemotongan baris dari
    // mesin teks Android, tidak memotong di tengah kata. Offset karakter
    // tiap baris dicatat untuk simpan/pulihkan posisi baca.
    List<String[]> wrap(float f, List<String[]> srcLines) {
        ArrayList arrayList = new ArrayList();
        TextPaint paint = new TextPaint(1);
        paint.setTypeface(this.arabFont);
        paint.setTextSize(arabPx());
        TextPaint paint2 = new TextPaint(1);
        paint2.setTypeface(this.sansFont);
        paint2.setTextSize(sp(13.0f));
        int width = Math.max(50, (int) f);
        int blockOffset = 0;
        // Blok Arab berurutan digabung mengalir penuh seperti mushaf,
        // supaya tidak ada baris pendek sendirian / halaman separuh kosong.
        List<String[]> merged = new ArrayList();
        for (String[] it : srcLines) {
            if (it[0].equals("arab") && !merged.isEmpty()
                    && merged.get(merged.size() - 1)[0].equals("arab")) {
                String[] last = merged.get(merged.size() - 1);
                merged.set(merged.size() - 1, new String[]{"arab", last[1] + " " + it[1]});
            } else merged.add(it);
        }
        for (String[] strArr : merged) {
            String str = strArr[0];
            String str2 = strArr[1];
            // Tanda waqaf (U+06D6..U+06DC) di data berdiri sendiri sesudah
            // spasi. Kalau digambar sebagai token sendiri per kata, glyph-nya
            // tampil terbalik (cermin). Nempelkan ke kata sebelumnya supaya
            // di-shape sebagai tanda di atas akhir kata, seperti mushaf.
            if (str.equals("arab") || str.equals("basmalah")) {
                str2 = str2.replaceAll("\\s+([\\u06D6-\\u06DC])", "$1");
            }
            if (str.equals("sub") || str.equals("basmalah")) {
                arrayList.add(new String[]{str, str2, "0", String.valueOf(blockOffset)});
            } else if (str.equals("arab")) {
                // Wrap per kata sendiri (bukan StaticLayout) supaya penanda
                // nomor ayat bintang-8 dihitung lebar aslinya dan tidak
                // pernah terpotong di batas baris.
                String[] toks = str2.trim().split("\\s+");
                float spaceW = arabPx() * 0.28f;
                ArrayList<String> cur = new ArrayList();
                float curW = 0.0f;
                int tokOffset = 0, lineOffset = 0;
                ArrayList<String[]> blockLines = new ArrayList();
                for (String tok : toks) {
                    if (tok.length() == 0) continue;
                    float tw = tokenW(tok, paint);
                    float add = cur.isEmpty() ? tw : curW + spaceW + tw;
                    if (!cur.isEmpty() && add > width) {
                        blockLines.add(new String[]{joinTokens(cur), String.valueOf(blockOffset + lineOffset)});
                        cur = new ArrayList();
                        curW = tw;
                        lineOffset = tokOffset;
                    } else {
                        curW = add;
                    }
                    cur.add(tok);
                    tokOffset += tok.length() + 1;
                }
                if (!cur.isEmpty()) {
                    blockLines.add(new String[]{joinTokens(cur), String.valueOf(blockOffset + lineOffset)});
                }
                for (int i = 0; i < blockLines.size(); i++) {
                    boolean justified = i < blockLines.size() - 1;
                    arrayList.add(new String[]{str, blockLines.get(i)[0],
                            justified ? "1" : "0", blockLines.get(i)[1]});
                }
            } else {
                TextPaint tp = str.equals("arab") ? paint : paint2;
                StaticLayout layout = StaticLayout.Builder.obtain(str2, 0, str2.length(), tp, width)
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .setLineSpacing(0, 1.35f)
                        .setIncludePad(false)
                        .build();
                for (int i = 0; i < layout.getLineCount(); i++) {
                    int ls = layout.getLineStart(i);
                    int le = layout.getLineEnd(i);
                    String line = str2.substring(ls, le).trim();
                    if (line.length() == 0) continue;
                    boolean justified = i < layout.getLineCount() - 1;
                    arrayList.add(new String[]{str, line, justified ? "1" : "0",
                            String.valueOf(blockOffset + ls)});
                }
            }
            blockOffset += str2.length() + 1;
        }
        return arrayList;
    }

    float lineH(String str) {
        if (str.equals("arab") || str.equals("basmalah")) {
            return arabPx() * 126.0f / 62.0f;
        }
        return str.equals("sub") ? arabPx() * 1.6f : sp(13.0f) * 1.45f;
    }

    void paginateSeg(Seg seg) {
        float width = getWidth();
        float height = getHeight();
        if (width == 0.0f || height == 0.0f) return;
        List<String[]> wrap = wrap((width - dp(56.0f)) - dp(36.0f), seg.lines);
        ArrayList<String[]> arrayList = new ArrayList();
        float f = 0.0f;
        int idx = 0;
        for (String[] strArr : wrap) {
            float lineH = lineH(strArr[0]);
            if (f + lineH > height - dp(126.0f) && !arrayList.isEmpty()) {
                Page pg = new Page(); pg.seg = seg; pg.idx = idx++; pg.lines = arrayList; pg.startOffset = arrayList.isEmpty()?0:Integer.parseInt(arrayList.get(0)[3]);
                this.pages.add(pg);
                arrayList = new ArrayList();
                f = 0.0f;
            }
            arrayList.add(strArr);
            f += lineH;
        }
        if (!arrayList.isEmpty() || idx == 0) {
            Page pg = new Page(); pg.seg = seg; pg.idx = idx; pg.lines = arrayList; pg.startOffset = arrayList.isEmpty()?0:Integer.parseInt(arrayList.get(0)[3]);
            this.pages.add(pg);
        }
    }

    void paginate() {
        if (getWidth() == 0.0f || getHeight() == 0.0f) return;
        this.pages = new ArrayList();
        for (Seg seg : this.segs) paginateSeg(seg);
        if (this.restoreOffset > 0 && !this.pages.isEmpty()) {
            int target = 0;
            for (int i = 0; i < this.pages.size(); i++) {
                Page pg = this.pages.get(i);
                if (pg.seg.babIdx != this.enteredBabIdx) break;
                if (pg.startOffset <= this.restoreOffset) target = i; else break;
            }
            this.scrollY = target * pageStep();
            this.restoreOffset = 0;
            this.lastPageIdx = -1;
            checkEntered();
        }
        if (this.scrollY > maxScroll()) this.scrollY = maxScroll();
    }

    @Override // android.view.View
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (getWidth() == 0) {
            return;
        }
        if (this.pages == null) {
            paginate();
        }
        float width = getWidth();
        float height = getHeight();
        this.p.setStyle(Paint.Style.FILL);
        this.p.setColor(-1);
        canvas.drawRect(0.0f, 0.0f, width, height, this.p);
        float pageStep = pageStep();
        int max = Math.max(0, (int) Math.floor(this.scrollY / pageStep));
        int min = Math.min(this.pages.size() - 1, max + 1);
        while (max <= min) {
            float f = (max * pageStep) - this.scrollY;
            if (f <= height && f + height >= 0.0f) {
                canvas.save();
                canvas.translate(0.0f, f);
                drawPage(canvas, max, width, height);
                canvas.restore();
            }
            max++;
        }
    }

    /* JADX WARN: Removed duplicated region for block: B:58:0x0447  */
    /* JADX WARN: Removed duplicated region for block: B:61:? A[RETURN, SYNTHETIC] */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    void drawPage(Canvas canvas, int i, float f, float f2) {
        float dp;
        String str;
        this.p.setStyle(Paint.Style.FILL);
        this.p.setColor(night ? 0xFF1B1B1B : -11180481);
        canvas.drawRect(0.0f, 0.0f, f, f2, this.p);
        if (this.bgCache == null || this.bgCache.getWidth() != (int) f || this.bgCache.getHeight() != (int) f2) {
            this.bgCache = Bitmap.createBitmap(Math.max(1, (int) f), Math.max(1, (int) f2), Bitmap.Config.ARGB_8888);
            Canvas bc = new Canvas(this.bgCache);
            Paint bp = new Paint(1);
            bp.setColor(night ? 0xFF242424 : -11772872);
            float dp2 = dp(44.0f);
            float f3 = dp2 / 2.0f;
            Path path = new Path();
            for (float f4 = f3; f4 < f2; f4 += dp2) {
                for (float f5 = f3; f5 < f; f5 += dp2) {
                    path.reset();
                    float dp3 = dp(9.0f);
                    path.moveTo(f5, f4 - dp3);
                    path.lineTo(f5 + dp3, f4);
                    path.lineTo(f5, f4 + dp3);
                    path.lineTo(f5 - dp3, f4);
                    path.close();
                    bc.drawPath(path, bp);
                }
            }
        }
        canvas.drawBitmap(this.bgCache, 0.0f, 0.0f, null);
        this.p.setColor(-3561396);
        canvas.drawRect(0.0f, 0.0f, f, dp(3.0f), this.p);
        canvas.drawRect(0.0f, f2 - dp(3.0f), f, f2, this.p);
        this.p.setColor(-2507142);
        RectF rectF = new RectF(dp(58.0f), dp(14.0f), dp(58.0f) + Math.min(0.48f * f, dp(200.0f)), dp(48.0f));
        canvas.drawRoundRect(rectF, dp(8.0f), dp(8.0f), this.p);
        this.p.setColor(-10860012);
        this.p.setTypeface(this.sansFont);
        this.p.setTextSize(sp(13.0f));
        this.p.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(this.judul, rectF.centerX(), rectF.centerY() + sp(5.0f), this.p);
        float dp4 = f - dp(42.0f);
        float dp5 = dp(34.0f);
        float dp6 = dp(24.0f);
        this.p.setColor(-2507142);
        Path path2 = new Path();
        float f6 = dp5 - dp6;
        path2.moveTo(dp4, f6);
        float f7 = dp4 + dp6;
        float f8 = 0.4f * dp6;
        float f9 = dp5 - f8;
        path2.quadTo(f7, f9, f7, dp5);
        float f10 = dp5 + f8;
        path2.quadTo(f7, f10, dp4, dp5 + dp6);
        float f11 = dp4 - dp6;
        path2.quadTo(f11, f10, f11, dp5);
        path2.quadTo(f11, f9, dp4, f6);
        canvas.drawPath(path2, this.p);
        this.p.setColor(-10860012);
        this.p.setTypeface(this.arabFont);
        this.p.setTextSize(sp(18.0f));
        Page pg = this.pages.get(i);
        int i2 = pg.idx + 1;
        canvas.drawText(MainActivity.arabNum(i2), dp4, dp5 + sp(7.0f), this.p);
        RectF rectF2 = new RectF(dp(28.0f), dp(62.0f), f - dp(28.0f), f2 - dp(46.0f));
        this.p.setColor(night ? 0xFF1B1B1B : 0xFFF5EFDC);
        canvas.drawRect(rectF2, this.p);
        this.p.setStyle(Paint.Style.STROKE);
        this.p.setStrokeWidth(dp(2.0f));
        this.p.setColor(-3561396);
        canvas.drawRect(rectF2, this.p);
        this.p.setStrokeWidth(dp(1.0f));
        this.p.setColor(-7693717);
        canvas.drawRect(new RectF(rectF2.left + dp(6.0f), rectF2.top + dp(6.0f), rectF2.right - dp(6.0f), rectF2.bottom - dp(6.0f)), this.p);
        this.p.setStyle(Paint.Style.FILL);
        String str2 = "";
        dp = rectF2.top + dp(18.0f);
        float dp7 = rectF2.left + dp(18.0f);
        float width = rectF2.width() - dp(36.0f);
        float f12 = dp;
        for (String[] strArr : pg.lines) {
            String str3 = strArr[0];
            String str4 = strArr[1];
            boolean equals = strArr[2].equals("1");
            float lineH = lineH(str3);
            if (str3.equals("sub")) {
                this.p.setColor(night ? 0xFFD8B45A : -7705313);
                this.p.setTypeface(this.arabFont);
                this.p.setTextSize(arabPx() * 0.8f);
                this.p.setTextAlign(Paint.Align.CENTER);
                canvas.drawText(str4, rectF2.centerX(), f12 + (0.68f * lineH), this.p);
            } else if (str3.equals("basmalah")) {
                this.p.setColor(night ? 0xFFE8E2D0 : 0xFF141414);
                this.p.setTypeface(this.arabFont);
                this.p.setTextSize(arabPx());
                this.p.setTextAlign(Paint.Align.CENTER);
                canvas.drawText(str4, rectF2.centerX(), f12 + (0.68f * lineH), this.p);
            } else if (str3.equals("arab")) {
                this.p.setColor(night ? 0xFFE8E2D0 : 0xFF141414);
                this.p.setTypeface(this.arabFont);
                this.p.setTextSize(arabPx());
                drawJustified(canvas, str4, dp7, width, f12 + (0.68f * lineH), equals);
            } else {
                this.p.setColor(night ? 0xFFCFC7AE : (str3.equals("arti") ? -10720416 : -12686562));
                this.p.setTypeface(this.sansFont);
                this.p.setTextSize(sp(13.0f));
                this.p.setTextAlign(Paint.Align.LEFT);
                canvas.drawText(str4, dp7, f12 + (0.7f * lineH), this.p);
            }
            f12 += lineH;
        }
        if (i + 1 < this.pages.size()) {
            for (String[] strArr2 : this.pages.get(i + 1).lines) {
                if (strArr2[0].equals("arab") || strArr2[0].equals("basmalah")) {
                    String[] split = strArr2[1].trim().split("\\s+");
                    if (split.length > 0) {
                        str2 = split[0];
                    }
                    if (str2.length() > 0) {
                        this.p.setColor(night ? 0xFFE8E2D0 : -792120);
                        this.p.setTypeface(this.arabFont);
                        this.p.setTextSize(sp(16.0f));
                        this.p.setTextAlign(Paint.Align.LEFT);
                        canvas.drawText(str2, dp(18.0f), f2 - dp(14.0f), this.p);
                        return;
                    }
                    return;
                }
            }
            if (str2.length() <= 0) {
            }
        }
    }

    static String joinTokens(List<String> toks) {
        StringBuilder sb = new StringBuilder();
        for (String t : toks) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(t);
        }
        return sb.toString();
    }

    // Penanda nomor ayat: token utuh \uFD3F<angka Arab>\uFD3E di data.
    // Kurung hias berisi teks (kutipan) bukan penanda, tetap glyph biasa.
    static boolean isMarker(String t) {
        if (t.length() < 3 || t.charAt(0) != '\uFD3F' || t.charAt(t.length() - 1) != '\uFD3E') return false;
        for (int i = 1; i < t.length() - 1; i++) {
            char c = t.charAt(i);
            if (!((c >= '\u0660' && c <= '\u0669') || (c >= '0' && c <= '9'))) return false;
        }
        return true;
    }

    float markerDia(String t, Paint paint) {
        float em = arabPx();
        Paint np = new Paint(paint);
        np.setTextSize(em * 0.42f);
        float nw = np.measureText(t.substring(1, t.length() - 1));
        return Math.max(em * 1.08f, nw + em * 0.55f);
    }

    // Lebar token penanda termasuk jarak 0.3em ke huruf kiri dan kanan.
    float tokenW(String t, Paint paint) {
        return isMarker(t) ? markerDia(t, paint) + arabPx() * 0.6f : paint.measureText(t);
    }

    // Varian B: bintang-8 (khatam) digambar sendiri, bukan glyph font.
    void drawMarkerStar8(Canvas canvas, String token, float cx, float baseline) {
        float em = arabPx();
        float r = markerDia(token, this.p) / 2.0f;
        float cy = baseline - em * 0.34f;
        int origColor = this.p.getColor();
        float origSize = this.p.getTextSize();
        Paint.Align origAlign = this.p.getTextAlign();
        for (int ring = 0; ring < 2; ring++) {
            float rr = ring == 0 ? r : r * 0.8f;
            Path path = new Path();
            for (int i = 0; i < 16; i++) {
                double ang = -Math.PI / 2.0 + i * Math.PI / 8.0;
                float rad = (i % 2 == 0) ? rr : rr * 0.84f;
                float x = cx + (float) (rad * Math.cos(ang));
                float y = cy + (float) (rad * Math.sin(ang));
                if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            path.close();
            if (ring == 0) {
                this.p.setStyle(Paint.Style.FILL);
                this.p.setColor(night ? 0xFF2A2519 : 0xFFF6EEDA);
                canvas.drawPath(path, this.p);
            }
            this.p.setStyle(Paint.Style.STROKE);
            this.p.setStrokeWidth(ring == 0 ? Math.max(2.0f, em * 0.045f) : Math.max(1.0f, em * 0.02f));
            this.p.setColor(night ? 0xFFD8B45A : 0xFFB0862B);
            canvas.drawPath(path, this.p);
        }
        this.p.setStyle(Paint.Style.FILL);
        this.p.setColor(night ? 0xFF7FD1BE : 0xFF0E6B5A);
        this.p.setTextSize(em * 0.42f);
        this.p.setTextAlign(Paint.Align.CENTER);
        // Angka digambar sendiri di tengah: selalu LTR, tidak ikut mirror bidi.
        canvas.drawText(token.substring(1, token.length() - 1), cx, cy + em * 0.15f, this.p);
        this.p.setColor(origColor);
        this.p.setTextSize(origSize);
        this.p.setTextAlign(origAlign);
    }

    void drawJustified(Canvas canvas, String str, float f, float f2, float f3, boolean z) {
        String[] split = str.trim().split("\\s+");
        float spaceW = arabPx() * 0.28f;
        float sum = 0.0f;
        float[] ws = new float[split.length];
        for (int i = 0; i < split.length; i++) {
            ws[i] = tokenW(split[i], this.p);
            sum += ws[i];
        }
        // Justifikasi penuh: semua baris rata kanan-kiri kecuali baris
        // terakhir blok (z=false), yang memakai jarak spasi alami.
        float gap = spaceW;
        if (z && split.length > 1) {
            gap = (f2 - sum) / (split.length - 1);
            if (gap < spaceW * 0.5f) gap = spaceW;
        }
        this.p.setTextAlign(Paint.Align.RIGHT);
        float xRight = f + f2;
        for (int i = 0; i < split.length; i++) {
            if (isMarker(split[i])) {
                drawMarkerStar8(canvas, split[i], xRight - ws[i] / 2.0f, f3);
                this.p.setTextAlign(Paint.Align.RIGHT);
            } else {
                canvas.drawText(split[i], xRight, f3, this.p);
            }
            xRight -= ws[i] + gap;
        }
    }
}
