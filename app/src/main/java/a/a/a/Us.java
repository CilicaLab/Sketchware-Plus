package a.a.a;

import android.content.Context;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.widget.RelativeLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.besome.sketch.beans.BlockBean;

import java.util.ArrayList;

public class Us extends Rs {
    public ArrayList<BlockBean> sa;
    public TextView ta;

    public Us(Context var1, String var2, String var3, String var4, String var5, ArrayList<BlockBean> var6) {
        super(var1, -1, var5, var2, var3, var4);
        this.sa = var6;
        this.oa = 2;
    }

    private TextView createTextView(String var1) {
        TextView var2 = new TextView(this.a);
        String var3 = this.c;
        String var4 = var1;
        if (var3 != null && !var3.isEmpty()) {
            var4 = this.c + " : " + var1;
        }

        var2.setText(var4);
        var2.setTextSize(10.0F);
        var2.setPadding(0, 0, 0, 0);
        var2.setGravity(16);
        var2.setTextColor(-1);
        var2.setTypeface(null, Typeface.BOLD);
        RelativeLayout.LayoutParams var5 = new RelativeLayout.LayoutParams(-2, this.G);
        var5.setMargins(0, 0, 0, 0);
        var2.setLayoutParams(var5);
        return var2;
    }

    public final int[] b(TextView var1) {
        Rect var2 = new Rect();
        var1.getPaint().getTextBounds(var1.getText().toString(), 0, var1.getText().length(), var2);
        return new int[]{var2.width(), var2.height()};
    }

    public ArrayList<BlockBean> getData() {
        return this.sa;
    }

    @Override
    public void k() {
        int var1 = this.w;
        int var2 = this.u;
        this.ta.setX((float)var1);
        this.ta.setY((float)var2);
        int[] var3 = this.b(this.ta);
        var2 = var3[0];
        int var4 = var3[1];
        var2 = this.w + var2 + this.x;
        int var5 = this.u;
        int var6 = this.G;
        int var7 = this.v;
        String var15 = this.c;
        var1 = var2;
        if (var15 != null && !var15.isEmpty()) {
            var1 = (int)((float)var2 + this.D * 8.0F);
        }

        int widthSum = var1;
        if (this.b.equals("b") || this.b.equals("d") || this.b.equals("s") || this.b.equals("a")) {
            widthSum = Math.max(widthSum, this.W);
        }

        if (this.b.equals(" ") || this.b.isEmpty() || this.b.equals("o")) {
            widthSum = Math.max(widthSum, this.aa);
        }

        if (this.b.equals("c") || this.b.equals("e")) {
            widthSum = Math.max(widthSum, this.ca);
        }

        int heightSum = Math.max(var5 + var6 + var7, this.u + var4 + this.v);
        this.a((float)widthSum, (float)heightSum, true);
    }

    @Override
    public void l() {
        byte var1 = 0;
        this.setDrawingCacheEnabled(false);
        float var2 = (float)this.W;
        float var3 = this.D;
        this.W = (int)(var2 * var3);
        this.aa = (int)((float)this.aa * var3);
        this.ba = (int)((float)this.ba * var3);
        this.ca = (int)((float)this.ca * var3);
        this.da = (int)((float)this.da * var3);
        String var4 = this.b;
        int var5 = var4.hashCode();
        if (var5 != 32) {
            if (var5 != 104) {
                if (var5 != 108) {
                    if (var5 != 112) {
                        if (var5 != 115) {
                            if (var5 != 118) {
                                switch (var5) {
                                    case 97:
                                        if (var4.equals("a")) {
                                            var1 = 7;
                                        }
                                        break;
                                    case 98:
                                        if (var4.equals("b")) {
                                            var1 = 1;
                                        }
                                        break;
                                    case 99:
                                        if (var4.equals("c")) {
                                            var1 = 8;
                                        }
                                        break;
                                    case 100:
                                        if (var4.equals("d")) {
                                            var1 = 3;
                                        }
                                        break;
                                    case 101:
                                        if (var4.equals("e")) {
                                            var1 = 9;
                                        }
                                        break;
                                    case 102:
                                        if (var4.equals("f")) {
                                            var1 = 10;
                                        }
                                        break;
                                    default:
                                        var1 = -1;
                                        break;
                                }
                            } else if (var4.equals("v")) {
                                var1 = 4;
                            } else {
                                var1 = -1;
                            }
                        } else if (var4.equals("s")) {
                            var1 = 2;
                        } else {
                            var1 = -1;
                        }
                    } else if (var4.equals("p")) {
                        var1 = 5;
                    } else {
                        var1 = -1;
                    }
                } else if (var4.equals("l")) {
                    var1 = 6;
                } else {
                    var1 = -1;
                }
            } else if (var4.equals("h")) {
                var1 = 11;
            } else {
                var1 = -1;
            }
        } else if (!var4.equals(" ")) {
            var1 = -1;
        }

        switch (var1) {
            case 1:
            case 2:
            case 3:
            case 4:
            case 5:
            case 6:
            case 7:
                this.fa = true;
                break;
            case 10:
                this.ga = true;
                break;
            case 11:
                this.ea = true;
                break;
            default:
                break;
        }

        this.ta = this.createTextView(this.T);
        this.addView(this.ta);
        this.e = ContextCompat.getColor(getContext(), sketchware.plus.R.color.scolor_dark_yellow_01);
        this.k();
    }
}
