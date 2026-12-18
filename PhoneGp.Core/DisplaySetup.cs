using System;
using System.Diagnostics;
using System.IO;
using System.Text;
using System.Threading;
using System.Windows.Forms;

namespace PhoneGP.Core
{
    /// <summary>
    /// 无显示器（headless）时给 Windows 接一块虚拟显示器：
    /// 优先用 usbmmidd 的 deviceinstaller64（enableidd 1），不行就重启已有的虚拟显示适配器设备。
    /// 接上之后桌面才有真正的分辨率可采集（否则 ddagrab / 桌面复制没有可抓的输出）。
    /// </summary>
    public static class DisplaySetup
    {
        const string Key = @"SOFTWARE\PhoneGP";
        static readonly string[] VirtualIds = { @"ROOT\DISPLAY\0000", @"ROOT\DISPLAY\0001" };

        public static int MonitorCount()
        {
            try { return Screen.AllScreens.Length; }
            catch { return 0; }
        }

        public static bool Headless { get { return MonitorCount() == 0; } }

        /// <summary>机器上有没有“已连接”的监视器设备（跨会话可用，session 0 里也能判断）。</summary>
        public static bool HasMonitorDevice()
        {
            string o = RunRaw(Path.Combine(Environment.SystemDirectory, "pnputil.exe"), "/enum-devices /connected /class Monitor");
            return o.IndexOf(@"DISPLAY\", StringComparison.OrdinalIgnoreCase) >= 0;
        }

        /// <summary>usbmmidd 这类没有 EDID 的虚拟屏，在设备树里是 Default_Monitor 实例（pnputil 输出是本地化的，只能认设备路径）。</summary>
        public static int VirtualMonitorDevices()
        {
            string o = RunRaw(Path.Combine(Environment.SystemDirectory, "pnputil.exe"), "/enum-devices /connected /class Monitor");
            int n = 0, at = 0;
            string key = @"DISPLAY\Default_Monitor\";
            while (true)
            {
                at = o.IndexOf(key, at, StringComparison.OrdinalIgnoreCase);
                if (at < 0) break;
                n++;
                at += key.Length;
            }
            return n;
        }

        /// <summary>把桌面扩展到新接的屏上（之前 Clone/仅内置 之类的拓扑会把新屏晾着不启用）。</summary>
        static void ExtendTopology()
        {
            try
            {
                Run(Path.Combine(Environment.SystemDirectory, "DisplaySwitch.exe"), "/extend");
                Thread.Sleep(1500);
            }
            catch { }
        }

        /// <summary>找到 usbmmidd 的 deviceinstaller64.exe（随项目 tools 目录一起分发）。</summary>
        public static string FindTool()
        {
            string dir = Cfg.AppDir ?? AppDomain.CurrentDomain.BaseDirectory;
            string[] cands =
            {
                Path.Combine(dir, "usbmmidd", "deviceinstaller64.exe"),
                @"D:\PhoneGP\tools\usbmmidd\v2\usbmmidd_v2\deviceinstaller64.exe",
                @"D:\PhoneGP\tools\usbmmidd\deviceinstaller64.exe",
                @"D:\GameViewer\bin\drivers\devcon.exe"
            };
            foreach (string c in cands) if (File.Exists(c)) return c;
            return null;
        }

        static string Run(string exe, string args, int timeoutMs = 20000)
        {
            string o = RunRaw(exe, args, timeoutMs);
            return o.Replace("\r", " ").Replace("\n", " ").Trim();
        }

        /// <summary>保留换行的版本（枚举设备时要按行数数）。</summary>
        static string RunRaw(string exe, string args, int timeoutMs = 20000)
        {
            try
            {
                var psi = new ProcessStartInfo(exe, args)
                {
                    CreateNoWindow = true,
                    UseShellExecute = false,
                    RedirectStandardOutput = true,
                    RedirectStandardError = true,
                    WorkingDirectory = Path.GetDirectoryName(exe),
                    StandardOutputEncoding = Encoding.UTF8,
                    StandardErrorEncoding = Encoding.UTF8
                };
                using (var p = Process.Start(psi))
                {
                    string o = p.StandardOutput.ReadToEnd();
                    string e = p.StandardError.ReadToEnd();
                    if (!p.WaitForExit(timeoutMs)) { try { p.Kill(true); } catch { } return "timeout"; }
                    return o + " " + e;
                }
            }
            catch (Exception ex) { return "err:" + ex.Message; }
        }

        /// <summary>调试：把 pnputil 的监视器输出原样打出来。</summary>
        public static string DumpMonitors()
        {
            return RunRaw(Path.Combine(Environment.SystemDirectory, "pnputil.exe"), "/enum-devices /connected /class Monitor");
        }

        static bool WaitMonitor(int ms)
        {
            int step = 0;
            while (step < ms)
            {
                if (HasMonitorDevice()) return true;
                Thread.Sleep(500);
                step += 500;
            }
            return HasMonitorDevice();
        }

        /// <summary>本进程接的虚拟屏：退出时要负责删掉。</summary>
        public static volatile bool Created;

        /// <summary>“我们接过虚拟屏”的标记文件，进程被强杀时下次启动靠它清理。</summary>
        static string Marker
        {
            get { return Path.Combine(Path.GetDirectoryName(BootStart.WatchLog) ?? @"C:\ProgramData\PhoneGP", "vd.created"); }
        }

        static void CreateMarker()
        {
            try
            {
                Directory.CreateDirectory(Path.GetDirectoryName(Marker));
                File.WriteAllText(Marker, DateTime.Now.ToString("yyyy-MM-dd HH:mm:ss"));
            }
            catch { }
        }

        static void ClearMarker()
        {
            try { if (File.Exists(Marker)) File.Delete(Marker); } catch { }
        }

        /// <summary>确保有显示器；返回一句话结果（给日志看）。force=true 时不管现有显示器，也要有一块虚拟屏。</summary>
        public static string Ensure(int waitMs = 12000, bool force = false)
        {
            int vd = VirtualMonitorDevices();
            int screens = MonitorCount();

            if (!force && screens > 0 && vd == 0)
                return "已有 " + screens + " 个显示器，不用接虚拟显示器";

            string tool = FindTool();
            bool iddTool = tool != null && tool.EndsWith("deviceinstaller64.exe", StringComparison.OrdinalIgnoreCase);

            // 已经挂着虚拟屏：不重复加（以前每启动一次就叠一块），只把桌面扩到它上面
            if (vd > 0)
            {
                if (screens <= 1) ExtendTopology();
                Created = true;
                CreateMarker();
                return "已有虚拟屏（Default_Monitor ×" + vd + "），桌面 " + MonitorCount() + " 块";
            }

            if (iddTool)
            {
                string r = Run(tool, "enableidd 1");
                int step = 0;
                while (step < waitMs && VirtualMonitorDevices() == 0) { Thread.Sleep(500); step += 500; }
                if (VirtualMonitorDevices() > 0)
                {
                    // 新屏在设备树里出现了，但桌面拓扑不一定启用它 → 直接扩展一次，再等它真的变成一块屏
                    ExtendTopology();
                    int wstep = 0;
                    while (wstep < 8000 && MonitorCount() <= screens) { Thread.Sleep(800); wstep += 800; if (wstep == 4000) ExtendTopology(); }
                    Created = true;
                    CreateMarker();
                    return "已接入虚拟显示器（usbmmidd enableidd 1），桌面 " + MonitorCount() + " 块" + (r.Length > 0 ? " · " + r : "");
                }
                Log("usbmmidd enableidd 1 没生效: " + r);
            }

            // 兜底：把已有的虚拟显示适配器重启一遍（有些驱动会在启动时补一块屏）
            foreach (string id in VirtualIds)
            {
                Run(Path.Combine(Environment.SystemDirectory, "pnputil.exe"), "/restart-device \"" + id + "\"");
                if (WaitMonitor(4000)) { Created = true; CreateMarker(); return "已接入虚拟显示器（重启 " + id + "）"; }
            }

            // 再兜底：GameViewer 自带的 devcon
            string devcon = @"D:\GameViewer\bin\drivers\devcon.exe";
            if (File.Exists(devcon))
            {
                foreach (string id in VirtualIds)
                {
                    Run(devcon, "enable @" + id);
                    if (WaitMonitor(3000)) { Created = true; CreateMarker(); return "已接入虚拟显示器（devcon enable " + id + "）"; }
                }
            }

            return "没接上虚拟显示器（" + (tool == null ? "没找到 deviceinstaller64.exe" : "驱动不响应")
                + (BootStart.IsAdmin() ? "" : "，需要以管理员身份运行") + "）";
        }

        /// <summary>退出时调用：只删本程序自己接的虚拟屏（强杀过的残留会在下次启动时清）。</summary>
        public static string DetachIfCreated()
        {
            bool marker = false;
            try { marker = File.Exists(Marker); } catch { }
            if (!Created && !marker) return "没有需要移除的虚拟显示器（本程序没接过）";
            return Detach();
        }

        /// <summary>清理上次被强杀留下的虚拟屏。</summary>
        public static string CleanupStale()
        {
            if (VirtualMonitorDevices() == 0) { ClearMarker(); return "没有残留的虚拟屏"; }
            return "清理残留: " + Detach();
        }

        /// <summary>拔掉 usbmmidd 虚拟屏（一块一块拔，直到拔干净）。</summary>
        public static string Detach()
        {
            string tool = FindTool();
            if (tool == null || !tool.EndsWith("deviceinstaller64.exe", StringComparison.OrdinalIgnoreCase))
                return "找不到 deviceinstaller64.exe";

            int removed = 0;
            for (int i = 0; i < 10; i++)
            {
                int before = VirtualMonitorDevices();
                if (before == 0) break;
                Run(tool, "enableidd 0");
                int after = before;
                int step = 0;
                while (step < 6000) { Thread.Sleep(800); step += 800; after = VirtualMonitorDevices(); if (after < before) break; }
                if (after < before) { removed++; continue; }
                break;
            }
            Created = false;
            ClearMarker();
            if (removed == 0) return "没有需要移除的虚拟显示器";
            return "已移除虚拟显示器 ×" + removed + "（桌面 " + MonitorCount() + " 块）";
        }

        static void Log(string s)
        {
            try
            {
                Directory.CreateDirectory(Path.GetDirectoryName(BootStart.WatchLog));
                File.AppendAllText(BootStart.WatchLog, DateTime.Now.ToString("yyyy-MM-dd HH:mm:ss  [display] ") + s + "\r\n");
            }
            catch { }
        }
    }
}
