using System;
using PhoneGP.Core;

class CliMain
{
    /// <summary>SYSTEM 身份跑登录界面采集时，用它找到某个真实用户的 settings.ini（取最新的那个）。</summary>
    static string FindUserSettings()
    {
        try
        {
            string best = null;
            DateTime bestT = DateTime.MinValue;
            foreach (string u in System.IO.Directory.GetDirectories(@"C:\Users"))
            {
                string f = System.IO.Path.Combine(u, @"AppData\Roaming\PhoneGP\settings.ini");
                if (!System.IO.File.Exists(f)) continue;
                DateTime t = System.IO.File.GetLastWriteTime(f);
                if (t > bestT) { bestT = t; best = f; }
            }
            return best;
        }
        catch { return null; }
    }

    static void Main(string[] args)
    {
        Cfg.LoadSettings();
        bool probeOnly = false;
        for (int i = 0; i < args.Length; i++)
        {
            switch (args[i])
            {
                case "--native": Cfg.Native = true; break;
                case "--auto-enc": Cfg.AutoEnc = true; break;
                case "--cpu": Cfg.ForceCpu = true; break;
                case "--probe": probeOnly = true; break;
                case "--no-auto-enc": Cfg.AutoEnc = false; break;
                case "--gpu-hot": Cfg.GpuHot = int.Parse(args[++i]); break;
                case "--gpu-cool": Cfg.GpuCool = int.Parse(args[++i]); break;
                case "--fps": Cfg.Fps = int.Parse(args[++i]); break;
                case "--qp": Cfg.Qp = int.Parse(args[++i]); break;
                case "--qpp": Cfg.QpP = int.Parse(args[++i]); break;
                case "--codec": Cfg.Codec = args[++i].ToLower(); break;
                case "--no-adb": Cfg.NoAdb = true; break;
                case "--audio": Cfg.Audio = true; break;
                case "--no-audio": Cfg.Audio = false; break;
                case "--audio-mode": Cfg.AudioMode = args[++i].ToLower(); break;
                case "--audio-kbps": Cfg.AudioMaxKbps = int.Parse(args[++i]); break;
                case "--audio-rate": Cfg.AudioMaxRate = int.Parse(args[++i]); break;
                case "--audiodev": Cfg.AudioDevice = args[++i]; break;
                case "--tonetest": AudioTone.Play(args[++i], 4); return;
                case "--vad-status":
                    Console.WriteLine(VirtualAudio.StatusText);
                    Console.WriteLine("安装包: " + VirtualAudio.Installer + (System.IO.File.Exists(VirtualAudio.Installer) ? " (已就绪)" : " (未下载)"));
                    return;
                case "--vad-prep":
                    Console.WriteLine(VirtualAudio.EnsureInstallerAsync().GetAwaiter().GetResult() ? "安装包就绪" : "准备失败");
                    return;
                case "--speaker":
                    {
                        string mode = args[++i];
                        if (mode == "on")
                        {
                            var r = DefaultAudioDevice.FindVirtualRender();
                            string prev = DefaultAudioDevice.Current;
                            if (r == null) { Console.WriteLine("没有虚拟声卡"); return; }
                            bool ok = DefaultAudioDevice.SetDefaultRender(r.Id);
                            Console.WriteLine("prev=" + prev);
                            Console.WriteLine(ok ? "现在默认输出 = " + r.Name : "切换失败");
                        }
                        else
                        {
                            string id = i + 1 < args.Length ? args[++i] : null;
                            Console.WriteLine(DefaultAudioDevice.SetDefaultRender(id) ? "已恢复 " + id : "恢复失败 " + id);
                        }
                        return;
                    }
                case "--audiodevs":
                    string def = AudioDevices.DefaultRenderId();
                    foreach (var e in AudioDevices.List())
                        Console.WriteLine((e.IsVirtual ? "[虚拟] " : "       ")
                            + (e.Id == def ? "[默认] " : "       ")
                            + e.Display + "  " + e.Id);
                    return;
                case "--apk": Cfg.Apk = args[++i]; break;
                case "--wireless": Cfg.Wireless = args[++i].Trim(); Cfg.LinkMode = "wireless"; break;
                case "--link": Cfg.LinkMode = args[++i].Trim().ToLowerInvariant(); break;
                case "--ffmpeg": Cfg.Ffmpeg = args[++i]; break;
                case "--adb": Cfg.Adb = args[++i]; break;
                case "--encoder": Cfg.NativeExe = args[++i]; break;
                case "--launch": Cfg.Launch = true; break;
                case "--bootwatch":
                    {
                        // 开机守护（计划任务以 SYSTEM 拉起，跑在 session 0）
                        string dir = AppContext.BaseDirectory;
                        string desk = System.IO.Path.Combine(dir, "PhoneGP.Desktop.exe");
                        if (!System.IO.File.Exists(desk))
                            desk = @"D:\PhoneGP\desktop\PhoneGp.Desktop\bin\Release\net8.0-windows10.0.19041.0\win-x64\PhoneGP.Desktop.exe";
                        string cli = System.IO.Path.Combine(dir, "PhoneGp.Cli.exe");
                        BootStart.WatchLoop(desk, "-Start -tray", cli);
                        return;
                    }
                case "--wlscreen":
                    {
                        // 调试：把 --screen 采集进程直接拉进 winlogon 桌面（真机未登录分支的机制验证）
                        uint sid = BootStart.ConsoleSession();
                        string self = System.IO.Path.Combine(AppContext.BaseDirectory, "PhoneGp.Cli.exe");
                        bool ok = BootStart.LaunchOnWinlogon(sid, self, "--screen");
                        Console.WriteLine("wlscreen session=" + sid + " -> " + ok);
                        return;
                    }
                case "--wlprobe":
                    {
                        uint sid = BootStart.ConsoleSession();
                        string cmd = System.IO.Path.Combine(Environment.SystemDirectory, "cmd.exe");
                        bool ok = BootStart.LaunchOnWinlogon(sid, cmd,
                            "/c echo ok> C:\\ProgramData\\PhoneGP\\wl.txt");
                        Console.WriteLine("winlogon probe session=" + sid + " -> " + ok);
                        return;
                    }
                case "--screen":
                    {
                        // 登录界面采集：SYSTEM 身份跑在 winlogon 安全桌面上，无窗口
                        string st = FindUserSettings();
                        if (st != null) { Cfg.SettingsOverride = st; Cfg.SettingsLoaded = false; Cfg.LoadSettings(); }
                        string lg = @"C:\ProgramData\PhoneGP\logon.log";
                        try
                        {
                            System.IO.Directory.CreateDirectory(@"C:\ProgramData\PhoneGP");
                            Diag.Logged += s => { try { System.IO.File.AppendAllText(lg, DateTime.Now.ToString("HH:mm:ss  ") + s + "\r\n"); } catch { } };
                            Diag.Say("=== 登录界面采集启动 ===  settings=" + (st ?? "默认") + "  session=" + Environment.UserName);
                        }
                        catch { }
                        BootStart.WriteCapturePid();
                        try { Engine.Start(); }
                        finally
                        {
                            BootStart.ClearCapturePid();
                            try { string dv = DisplaySetup.DetachIfCreated(); Diag.Say("显示器 : " + dv); } catch { }
                            Diag.Say("=== 登录界面采集退出 ===");
                        }
                        return;
                    }
                case "--vd":
                    {
                        string act = i + 1 < args.Length ? args[++i].ToLowerInvariant() : "status";
                        if (act == "on") Console.WriteLine(DisplaySetup.Ensure(15000, true));
                        else if (act == "off") Console.WriteLine(DisplaySetup.Detach());
                        else if (act == "dump") Console.WriteLine(DisplaySetup.DumpMonitors());
                        else Console.WriteLine("screens=" + DisplaySetup.MonitorCount()
                            + "  monitorDevice=" + DisplaySetup.HasMonitorDevice()
                            + "  virtualMonitors=" + DisplaySetup.VirtualMonitorDevices()
                            + "  tool=" + (DisplaySetup.FindTool() ?? "无"));
                        return;
                    }
                case "--boot":
                    {
                        // 测试/脚本入口：--boot on|off|status
                        string act = i + 1 < args.Length ? args[++i].ToLowerInvariant() : "status";
                        if (act == "on")
                            Console.WriteLine(BootStart.Create(System.IO.Path.Combine(AppContext.BaseDirectory, "PhoneGp.Cli.exe"), "--bootwatch"));
                        else if (act == "off")
                            Console.WriteLine(BootStart.Delete());
                        else
                            Console.WriteLine("开机自启：" + (BootStart.IsInstalled() ? "已开启" : "未开启")
                                + "  管理员=" + BootStart.IsAdmin());
                        return;
                    }
            }
        }
        if (probeOnly)
        {
            Engine.ProbeHardware();
            Console.WriteLine("显卡: " + Engine.HardwareSummary());
            Console.WriteLine("Intel 核显可用: " + Cfg.IgpuAvailable + (Cfg.IgpuAvailable ? " (" + Cfg.IgpuName + ")" : ""));
            return;
        }
        Diag.Say("CLI start: native=" + Cfg.Native + " fps=" + Cfg.Fps + " qp=" + Cfg.Qp + "/" + Cfg.QpP
                 + " audio=" + Cfg.Audio + " adb=" + Cfg.NoAdb);
        AppDomain.CurrentDomain.ProcessExit += (s, e) => { try { DisplaySetup.DetachIfCreated(); } catch { } };
        Console.CancelKeyPress += (s, e) => { try { DisplaySetup.DetachIfCreated(); } catch { } };
        Engine.Start();
        Console.ReadLine();
        try { DisplaySetup.DetachIfCreated(); } catch { }
    }
}
