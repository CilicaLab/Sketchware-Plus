package com.besome.sketch.lib.base;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Environment;

import androidx.annotation.NonNull;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import a.a.a.Sp;
import a.a.a.mB;
import mod.hey.studios.util.Helper;
import sketchware.plus.R;
import sketchware.plus.utility.FileUtil;

public abstract class BasePermissionAppCompatActivity extends BaseAppCompatActivity {

    public boolean f(int i) {
        boolean j = isStoragePermissionGranted();
        if (!j) {
            i(i);
        }
        return j;
    }

    public abstract void g(int i);

    public abstract void h(int i);

    public void i(int i) {
        if (!Sp.a) {
            MaterialAlertDialogBuilder dialog = new MaterialAlertDialogBuilder(this);
            dialog.setTitle(Helper.getResString(R.string.common_message_permission_title_storage));
            dialog.setIcon(R.drawable.break_warning_96_red);
            dialog.setMessage(Helper.getResString(R.string.common_message_permission_storage));
            dialog.setPositiveButton(Helper.getResString(R.string.common_word_ok), (v, which) -> {
                if (!mB.a()) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        FileUtil.requestAllFilesAccessPermission(this);
                    }
                    if (Build.VERSION.SDK_INT >= 33) {
                        ActivityCompat.requestPermissions(this,
                                new String[]{
                                        Manifest.permission.READ_MEDIA_IMAGES,
                                        Manifest.permission.READ_MEDIA_VIDEO,
                                        Manifest.permission.READ_MEDIA_AUDIO,
                                        Manifest.permission.READ_EXTERNAL_STORAGE,
                                        Manifest.permission.WRITE_EXTERNAL_STORAGE,
                                        Manifest.permission.POST_NOTIFICATIONS
                                },
                                i);
                    } else {
                        ActivityCompat.requestPermissions(this,
                                new String[]{
                                        Manifest.permission.WRITE_EXTERNAL_STORAGE,
                                        Manifest.permission.READ_EXTERNAL_STORAGE
                                },
                                i);
                    }
                    v.dismiss();
                }
            });
            dialog.setNegativeButton(Helper.getResString(R.string.common_word_cancel), (v, which) -> {
                l();
                v.dismiss();
            });
            dialog.setOnDismissListener(dialog1 -> Sp.a = false);
            dialog.setCancelable(false);
            // dialog.setCanceledOnTouchOutside(false);
            dialog.show();
            Sp.a = true;
        }
    }

    @Override
    public boolean isStoragePermissionGranted() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (Environment.isExternalStorageManager()) {
                return true;
            }
        }
        if (Build.VERSION.SDK_INT >= 33) {
            return ContextCompat.checkSelfPermission(getApplicationContext(), Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
                    || ContextCompat.checkSelfPermission(getApplicationContext(), Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
        }
        return ContextCompat.checkSelfPermission(getApplicationContext(),
                Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
                && ContextCompat.checkSelfPermission(getApplicationContext(), Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    public abstract void l();

    public abstract void m();

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (isStoragePermissionGranted()) {
            g(requestCode);
            return;
        }
        for (int k = 0; k < grantResults.length; k++) {
            if (grantResults[k] == PackageManager.PERMISSION_GRANTED) {
                g(requestCode);
                return;
            }
        }
        j(requestCode);
    }

    public void j(int i) {
        if (!Sp.a) {
            MaterialAlertDialogBuilder dialog = new MaterialAlertDialogBuilder(this);
            dialog.setTitle(Helper.getResString(R.string.common_message_permission_title_storage));
            dialog.setIcon(R.drawable.break_warning_96_red);
            dialog.setMessage(Helper.getResString(R.string.common_message_permission_storage1));
            dialog.setPositiveButton(Helper.getResString(R.string.common_word_settings), (v, which) -> {
                if (!mB.a()) {
                    h(i);
                    v.dismiss();
                }
            });
            dialog.setNegativeButton(Helper.getResString(R.string.common_word_cancel), (v, which) -> {
                m();
                v.dismiss();
            });
            dialog.setOnDismissListener(dialog1 -> Sp.a = false);
            dialog.setCancelable(false);
            // dialog.setCanceledOnTouchOutside(false);
            dialog.show();
            Sp.a = true;
        }
    }
}
