package a.a.a;

import com.besome.sketch.beans.ProjectLibraryBean;
import sketchware.plus.utility.FileUtil;
import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class jC {

    public static final ExecutorService projectOperationsExecutor = Executors.newFixedThreadPool(Math.max(4, Runtime.getRuntime().availableProcessors()));
    public static eC a;
    public static hC b;
    public static kC c;
    public static iC d;

    private static final Object LOCK_A = new Object();
    private static final Object LOCK_B = new Object();
    private static final Object LOCK_C = new Object();
    private static final Object LOCK_D = new Object();

    public static void a() {
        synchronized (LOCK_A) { a = null; }
        synchronized (LOCK_B) { b = null; }
        synchronized (LOCK_C) { c = null; }
        synchronized (LOCK_D) { d = null; }
    }

    public static void b() {
        synchronized (LOCK_A) {
            if (a != null) {
                try {
                    a.i();
                } catch (Exception ignored) {}
                a = null;
            }
        }
    }

    public static void c() {
        synchronized (LOCK_B) {
            if (b != null) {
                try {
                    b.k();
                } catch (Exception ignored) {}
                b = null;
            }
        }
    }

    public static void d() {
        synchronized (LOCK_D) {
            if (d != null) {
                try {
                    d.j();
                } catch (Exception ignored) {}
                d = null;
            }
        }
    }

    public static void e() {
        synchronized (LOCK_C) {
            if (c != null) {
                try {
                    c.t();
                } catch (Exception ignored) {}
                c = null;
            }
        }
    }

    public static hC b(String str) {
        return b(str, true);
    }

    public static iC c(String str) {
        return c(str, true);
    }

    public static kC d(String str) {
        return d(str, true);
    }

    public static hC b(String str, boolean z) {
        if (str == null || str.trim().isEmpty()) {
            return null;
        }
        synchronized (LOCK_B) {
            try {
                if (b != null && (b.e == null || !str.equals(b.e))) {
                    c();
                }
                if (b == null) {
                    b = new hC(str);
                    if (!z) {
                        b.i();
                    } else if (b.g()) {
                        b.h();
                    } else {
                        b.i();
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
                if (b == null) {
                    try {
                        b = new hC(str);
                    } catch (Exception ignored) {}
                }
            }
            return b;
        }
    }

    public static iC c(String str, boolean z) {
        if (str == null || str.trim().isEmpty()) {
            return null;
        }
        synchronized (LOCK_D) {
            try {
                if (d != null && (d.a == null || !str.equals(d.a))) {
                    d();
                }
                if (d == null) {
                    d = new iC(str);
                    if (!z) {
                        d.i();
                    } else if (d.g()) {
                        d.h();
                    } else {
                        d.i();
                    }
                }
                loadFirebaseLibraryFromDisk(str, d);
            } catch (Exception e) {
                e.printStackTrace();
                if (d == null) {
                    try {
                        d = new iC(str);
                    } catch (Exception ignored) {}
                }
            }
            return d;
        }
    }

    public static void saveFirebaseLibraryToDisk(String sc_id, ProjectLibraryBean bean) {
        try {
            if (sc_id != null && bean != null) {
                String path = wq.b(sc_id) + File.separator + "firebase_library.json";
                String json = new com.google.gson.Gson().toJson(bean);
                FileUtil.writeFile(path, json);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static ProjectLibraryBean loadFirebaseLibraryFromDisk(String sc_id) {
        try {
            if (sc_id != null) {
                String path = wq.b(sc_id) + File.separator + "firebase_library.json";
                if (FileUtil.isExistFile(path)) {
                    String json = FileUtil.readFile(path);
                    if (json != null && !json.trim().isEmpty()) {
                        return new com.google.gson.Gson().fromJson(json, ProjectLibraryBean.class);
                    }
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return null;
    }

    public static void loadFirebaseLibraryFromDisk(String sc_id, iC libraryManager) {
        if (sc_id == null || libraryManager == null) return;
        try {
            ProjectLibraryBean diskBean = loadFirebaseLibraryFromDisk(sc_id);
            if (diskBean != null) {
                String useYn = diskBean.useYn != null ? diskBean.useYn.trim() : "";
                String r1 = diskBean.reserved1 != null ? diskBean.reserved1.trim() : "";
                String r2 = diskBean.reserved2 != null ? diskBean.reserved2.trim() : "";
                boolean diskHasData = "Y".equalsIgnoreCase(useYn) || !r1.isEmpty() || !r2.isEmpty();
                if (diskHasData) {
                    libraryManager.c = diskBean;
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static String cleanStringValue(String str) {
        return str != null ? str.trim() : "";
    }

    public static kC d(String str, boolean z) {
        if (str == null || str.trim().isEmpty()) {
            return null;
        }
        synchronized (LOCK_C) {
            try {
                if (c != null && (c.i == null || !str.equals(c.i))) {
                    e();
                }
                if (c == null) {
                    c = new kC(str);
                    if (!z) {
                        c.s();
                    } else if (c.q()) {
                        c.r();
                    } else {
                        c.s();
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
                if (c == null) {
                    try {
                        c = new kC(str);
                    } catch (Exception ignored) {}
                }
            }
            return c;
        }
    }

    public static eC a(String str) {
        return a(str, true);
    }

    public static eC a(String str, boolean z) {
        if (str == null || str.trim().isEmpty()) {
            return null;
        }
        synchronized (LOCK_A) {
            try {
                if (a != null && (a.a == null || !str.equals(a.a))) {
                    b();
                }
                if (a == null) {
                    a = new eC(str);
                    if (!z) {
                        a.g();
                        a.e();
                    } else {
                        if (a.d()) {
                            a.h();
                        } else {
                            a.g();
                        }
                        if (a.c()) {
                            a.f();
                        } else {
                            a.e();
                        }
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
                if (a == null) {
                    try {
                        a = new eC(str);
                    } catch (Exception ignored) {}
                }
            }
            return a;
        }
    }
}
