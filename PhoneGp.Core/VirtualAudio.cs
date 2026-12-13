using System;
using System.Diagnostics;
using System.IO;
using System.IO.Compression;
using System.Linq;
using System.Net.Http;
using System.Threading.Tasks;

namespace PhoneGP.Core
{
    /// <summary>
    /// 虚拟声卡（VB-Audio Virtual Cable）的安装 / 卸载。
    /// 装好后系统里会多出「CABLE Input(播放)」和「CABLE Output(录音)」两个端点：
    /// 把游戏/系统声音送到 CABLE Input，我们就能从 CABLE Output 原样采到数字音频，
    /// 不受独占模式、音量混合、采集抖动影响。
    /// </summary>
    public static class VirtualAudio
    {
        public const string DirName = @"D:\PhoneGP\tools\virtual-audio";
        const string PackUrl = "https://download.vb-audio.com/Download_CABLE/VBCABLE_Driver_Pack45.zip";
        const string SetupName = "VBCABLE_Setup_x64.exe";

        public static string Installer => Path.Combine(DirName, SetupName);

        public static bool Installed
        {
            get { return AudioDevices.List().Any(e => e.IsVirtual); }
        }

        public static string StatusText
        {
            get
            {
                var caps = AudioDevices.List().Where(e => e.IsVirtual).ToList();
                if (caps.Count == 0) return "未安装虚拟声卡";
                return "已安装：" + string.Join(" / ", caps.Select(e => e.Display));
            }
        }

        /// <summary>如果本地没有安装包就从官网下载（约 1.3MB）。</summary>
        public static async Task<bool> EnsureInstallerAsync()
        {
            if (File.Exists(Installer)) return true;
            Directory.CreateDirectory(DirName);

            string zip = Path.Combine(DirName, "VBCABLE_Driver_Pack.zip");
            Diag.Say("[虚拟声卡] 正在下载安装包…");
            try
            {
                using (var http = new HttpClient())
                {
                    http.Timeout = TimeSpan.FromMinutes(3);
                    byte[] data = await http.GetByteArrayAsync(PackUrl);
                    File.WriteAllBytes(zip, data);
                }
                Diag.Say("[虚拟声卡] 下载完成 " + (new FileInfo(zip).Length / 1024) + " KB");
            }
            catch (Exception ex)
            {
                Diag.Say("[虚拟声卡] 下载失败: " + ex.Message);
                return false;
            }

            try
            {
                string tmp = Path.Combine(DirName, "unpack");
                if (Directory.Exists(tmp)) Directory.Delete(tmp, true);
                ZipFile.ExtractToDirectory(zip, tmp);
                // 包里可能还套一层目录，递归找 setup
                string setup = Directory.GetFiles(tmp, "VBCABLE_Setup_x64.exe", SearchOption.AllDirectories).FirstOrDefault()
                            ?? Directory.GetFiles(tmp, "VBCABLE_Setup.exe", SearchOption.AllDirectories).FirstOrDefault();
                if (setup == null) { Diag.Say("[虚拟声卡] 安装包里没找到 setup"); return false; }
                File.Copy(setup, Installer, true);
                // 驱动文件要和 setup 放一起，setup 才会去安装
                foreach (var f in Directory.GetFiles(Path.GetDirectoryName(setup)))
                {
                    string dst = Path.Combine(DirName, Path.GetFileName(f));
                    if (!File.Exists(dst)) File.Copy(f, dst, true);
                }
                Diag.Say("[虚拟声卡] 安装包就绪: " + Installer);
                return true;
            }
            catch (Exception ex)
            {
                Diag.Say("[虚拟声卡] 解包失败: " + ex.Message);
                return false;
            }
        }

        /// <summary>静默安装（会弹一次 UAC）。</summary>
        public static async Task<bool> InstallAsync()
        {
            if (Installed)
            {
                Diag.Say("[虚拟声卡] 已经装好了，无需重复安装");
                return true;
            }
            if (!await EnsureInstallerAsync()) return false;

            Diag.Say("[虚拟声卡] 请求管理员权限安装…");
            int code = await RunElevated(Installer, "-i -h");
            if (code == 0 || code == 3010)   // 3010 = 成功但需重启
            {
                // 驱动枚举有延迟，最多等 8 秒
                for (int i = 0; i < 16; i++)
                {
                    await Task.Delay(500);
                    if (Installed) break;
                }
                bool ok = Installed;
                Diag.Say(ok ? "[虚拟声卡] 安装成功，已出现 CABLE 端点" : "[虚拟声卡] 安装程序返回成功，但还没枚举到设备（可能要重启）");
                return ok;
            }
            Diag.Say("[虚拟声卡] 安装失败，返回码 " + code + "（UAC 被拒绝时是 1223）");
            return false;
        }

        /// <summary>卸载（同样弹 UAC）。</summary>
        public static async Task<bool> UninstallAsync()
        {
            if (!Installed)
            {
                Diag.Say("[虚拟声卡] 当前没装，无需卸载");
                return true;
            }
            if (!await EnsureInstallerAsync()) return false;

            Diag.Say("[虚拟声卡] 请求管理员权限卸载…");
            int code = await RunElevated(Installer, "-u -h");
            for (int i = 0; i < 16; i++)
            {
                await Task.Delay(500);
                if (!Installed) break;
            }
            bool ok = !Installed;
            Diag.Say(ok ? "[虚拟声卡] 卸载完成" : "[虚拟声卡] 卸载后仍能枚举到虚拟声卡（可能要重启，返回码 " + code + "）");
            return ok;
        }

        /// <summary>打开 Windows 声音设置，方便把默认输出切到 CABLE Input。</summary>
        public static void OpenSoundSettings()
        {
            try { Process.Start(new ProcessStartInfo("ms-settings:sound") { UseShellExecute = true }); }
            catch (Exception ex) { Diag.Say("打开声音设置失败: " + ex.Message); }
        }

        static async Task<int> RunElevated(string exe, string args)
        {
            try
            {
                var psi = new ProcessStartInfo(Path.GetFileName(exe), args)
                {
                    WorkingDirectory = Path.GetDirectoryName(exe),
                    UseShellExecute = true,
                    Verb = "runas",   // 触发 UAC
                };
                using (var p = Process.Start(psi))
                {
                    if (p == null) return -1;
                    await p.WaitForExitAsync();
                    return p.ExitCode;
                }
            }
            catch (Exception ex)
            {
                Diag.Say("[虚拟声卡] 启动安装程序失败: " + ex.Message);
                return -1;
            }
        }
    }
}
