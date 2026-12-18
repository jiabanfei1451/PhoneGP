using System;
using System.Runtime.InteropServices;

namespace PhoneGp.Desktop
{
    /// <summary>
    /// 任务栏右下角托盘图标（纯 Win32 Shell_NotifyIcon，不引 WinForms）：
    /// 左键点图标 → 显示界面；右键 → 菜单「显示界面 / 退出」。
    /// </summary>
    internal class TrayIcon
    {
        const int WM_APP = 0x8000;
        const int WM_TRAY = WM_APP + 100;

        const int NIF_MESSAGE = 0x00000001;
        const int NIF_ICON = 0x00000002;
        const int NIF_TIP = 0x00000004;
        const int NIM_ADD = 0x00000000;
        const int NIM_DELETE = 0x00000002;

        const int WM_LBUTTONUP = 0x0202;
        const int WM_LBUTTONDBLCLK = 0x0203;
        const int WM_RBUTTONUP = 0x0205;

        const int TPM_RETURNCMD = 0x0100;
        const int TPM_NONOTIFY = 0x0080;

        IntPtr _hwnd = IntPtr.Zero;
        bool _added;
        WndProcDelegate _proc;      // 必须留着引用，否则会被 GC
        IntPtr _oldProc = IntPtr.Zero;

        public Action OnShow;
        public Action OnExit;

        public bool Install(IntPtr hwnd, string tip)
        {
            _hwnd = hwnd;
            try
            {
                _proc = WndProc;
                _oldProc = SetWindowLongPtr(hwnd, GWLP_WNDPROC, Marshal.GetFunctionPointerForDelegate(_proc));

                var nid = new NOTIFYICONDATA();
                nid.cbSize = Marshal.SizeOf(typeof(NOTIFYICONDATA));
                nid.hWnd = hwnd;
                nid.uID = 1;
                nid.uFlags = NIF_MESSAGE | NIF_ICON | NIF_TIP;
                nid.uCallbackMessage = WM_TRAY;
                nid.hIcon = LoadAppIcon();
                nid.szTip = tip ?? "手机看电脑";
                _added = Shell_NotifyIcon(NIM_ADD, ref nid);
                return _added;
            }
            catch { return false; }
        }

        public void Remove()
        {
            try
            {
                if (_added)
                {
                    var nid = new NOTIFYICONDATA();
                    nid.cbSize = Marshal.SizeOf(typeof(NOTIFYICONDATA));
                    nid.hWnd = _hwnd;
                    nid.uID = 1;
                    Shell_NotifyIcon(NIM_DELETE, ref nid);
                    _added = false;
                }
                if (_oldProc != IntPtr.Zero && _hwnd != IntPtr.Zero)
                {
                    SetWindowLongPtr(_hwnd, GWLP_WNDPROC, _oldProc);
                    _oldProc = IntPtr.Zero;
                }
            }
            catch { }
        }

        IntPtr WndProc(IntPtr hWnd, uint msg, IntPtr wParam, IntPtr lParam)
        {
            try
            {
                if (msg == WM_TRAY)
                {
                    int m = (int)(lParam.ToInt64() & 0xFFFF);
                    if (m == WM_LBUTTONUP || m == WM_LBUTTONDBLCLK) { if (OnShow != null) OnShow(); return IntPtr.Zero; }
                    if (m == WM_RBUTTONUP) { ShowMenu(); return IntPtr.Zero; }
                }
            }
            catch { }
            return CallWindowProc(_oldProc, hWnd, msg, wParam, lParam);
        }

        void ShowMenu()
        {
            IntPtr menu = CreatePopupMenu();
            AppendMenu(menu, 0, 1, "显示界面");
            AppendMenu(menu, 0, 2, "退出");

            POINT pt;
            GetCursorPos(out pt);
            SetForegroundWindow(_hwnd);
            int cmd = TrackPopupMenuEx(menu, TPM_RETURNCMD | TPM_NONOTIFY, pt.X, pt.Y, _hwnd, IntPtr.Zero);
            DestroyMenu(menu);
            PostMessage(_hwnd, 0, IntPtr.Zero, IntPtr.Zero);

            if (cmd == 1) { if (OnShow != null) OnShow(); }
            else if (cmd == 2) { if (OnExit != null) OnExit(); }
        }

        static IntPtr LoadAppIcon()
        {
            try
            {
                IntPtr small = IntPtr.Zero, big = IntPtr.Zero;
                string exe = Environment.ProcessPath;
                if (ExtractIconEx(exe, 0, out big, out small, 1) > 0)
                {
                    if (big != IntPtr.Zero) DestroyIcon(big);
                    if (small != IntPtr.Zero) return small;
                }
            }
            catch { }
            return LoadIcon(IntPtr.Zero, (IntPtr)32512); // IDI_APPLICATION
        }

        // ---------------- Win32 ----------------
        delegate IntPtr WndProcDelegate(IntPtr hWnd, uint msg, IntPtr wParam, IntPtr lParam);

        [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Unicode)]
        struct NOTIFYICONDATA
        {
            public int cbSize;
            public IntPtr hWnd;
            public int uID;
            public int uFlags;
            public int uCallbackMessage;
            public IntPtr hIcon;
            [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 128)] public string szTip;
            public int dwState;
            public int dwStateMask;
            [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 256)] public string szInfo;
            public int uTimeoutOrVersion;
            [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 64)] public string szInfoTitle;
            public int dwInfoFlags;
            public Guid guidItem;
            public IntPtr hBalloonIcon;
        }

        [StructLayout(LayoutKind.Sequential)]
        struct POINT { public int X, Y; }

        const int GWLP_WNDPROC = -4;

        [DllImport("user32.dll", SetLastError = true, EntryPoint = "SetWindowLongPtrW", CharSet = CharSet.Unicode)]
        static extern IntPtr SetWindowLongPtr(IntPtr hWnd, int index, IntPtr newLong);

        [DllImport("user32.dll", CharSet = CharSet.Unicode)]
        static extern IntPtr CallWindowProc(IntPtr prev, IntPtr hWnd, uint msg, IntPtr wParam, IntPtr lParam);

        [DllImport("shell32.dll", CharSet = CharSet.Unicode)]
        static extern bool Shell_NotifyIcon(int message, ref NOTIFYICONDATA data);

        [DllImport("user32.dll")]
        static extern IntPtr CreatePopupMenu();

        [DllImport("user32.dll", CharSet = CharSet.Unicode)]
        static extern bool AppendMenu(IntPtr menu, int flags, int id, string text);

        [DllImport("user32.dll")]
        static extern int TrackPopupMenuEx(IntPtr menu, int flags, int x, int y, IntPtr hwnd, IntPtr tpm);

        [DllImport("user32.dll")]
        static extern bool DestroyMenu(IntPtr menu);

        [DllImport("user32.dll")]
        static extern bool SetForegroundWindow(IntPtr hwnd);

        [DllImport("user32.dll")]
        static extern bool GetCursorPos(out POINT pt);

        [DllImport("user32.dll", CharSet = CharSet.Unicode)]
        static extern bool PostMessage(IntPtr hwnd, uint msg, IntPtr w, IntPtr l);

        [DllImport("user32.dll")]
        static extern IntPtr LoadIcon(IntPtr inst, IntPtr name);

        [DllImport("shell32.dll", CharSet = CharSet.Unicode)]
        static extern int ExtractIconEx(string file, int index, out IntPtr large, out IntPtr small, int count);

        [DllImport("user32.dll")]
        static extern bool DestroyIcon(IntPtr icon);
    }
}
