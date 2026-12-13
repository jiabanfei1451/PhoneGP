using System;
using PhoneGP.Core;

class CliMain
{
    static void Main(string[] args)
    {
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
                case "--ffmpeg": Cfg.Ffmpeg = args[++i]; break;
                case "--adb": Cfg.Adb = args[++i]; break;
                case "--encoder": Cfg.NativeExe = args[++i]; break;
                case "--launch": Cfg.Launch = true; break;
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
        Engine.Start();
        Console.ReadLine();
    }
}
