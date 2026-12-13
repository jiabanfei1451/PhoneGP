using System;
using System.Collections.Generic;
using System.IO;
using System.Threading;
using System.Threading.Tasks;
using Microsoft.UI;
using Microsoft.UI.Windowing;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Controls.Primitives;
using Microsoft.UI.Xaml.Media;
using PhoneGP.Core;
using Windows.Graphics;
using Windows.UI;

namespace PhoneGp.Desktop
{
    public sealed partial class MainWindow : Window
    {
        private const int MaxLogLines = 400;
        private readonly List<string> _log = new List<string>();
        private bool _running;
        private Thread _worker;

        public MainWindow()
        {
            this.InitializeComponent();
            this.Title = "手机看电脑 · 控制台";

            var hwnd = WinRT.Interop.WindowNative.GetWindowHandle(this);
            var id = Win32Interop.GetWindowIdFromWindow(hwnd);
            var appWindow = AppWindow.GetFromWindowId(id);
            appWindow.Resize(new SizeInt32(1160, 980));

            FfmpegBox.Text = @"D:\PhoneGP\tools\ffmpeg\ffmpeg.exe";
            AdbBox.Text = @"D:\Tool\AndroidSDK\SDK\platform-tools\adb.exe";
            ApkBox.Text = @"D:\PhoneGP\apk\PhoneGP.apk";
            Cfg.LoadSettings();
            string wl = Cfg.Wireless ?? "";
            int colon = wl.LastIndexOf(':');
            if (colon > 0)
            {
                WlanIpBox.Text = wl.Substring(0, colon);
                WlanPortBox.Text = wl.Substring(colon + 1);
            }
            int modeIdx = Cfg.LinkMode == "usb" ? 1 : Cfg.LinkMode == "wireless" ? 2 : 0;
            LinkModeBox.SelectedIndex = modeIdx;
            WlanPanel.Visibility = modeIdx == 1 ? Visibility.Collapsed : Visibility.Visible;

            // 先探测有没有 Intel 核显 / 驱动，再决定「核显兜底」能不能点
            Engine.ProbeHardware();
            IgpuSwitch.IsEnabled = Cfg.IgpuAvailable;
            IgpuSwitch.IsOn = Cfg.IgpuAvailable;
            if (Cfg.IgpuAvailable)
                GpuStatus.Text = "显卡：" + Engine.HardwareSummary() + "\n核显兜底可用（独显忙时切 QSV）";
            else
                GpuStatus.Text = "显卡：" + Engine.HardwareSummary() + "\n未检测到 Intel 核显（BIOS 未开启或没装驱动），核显兜底不可用，独显忙时只能切 CPU。";

            Diag.Logged += OnLog;
            Engine.StatsChanged += OnStats;
            Closed += (s, e) =>
            {
                StopEngine();
                if (_speakerMode && _prevDefault != null)
                {
                    try { DefaultAudioDevice.SetDefaultRender(_prevDefault); } catch { }
                }
                Diag.Logged -= OnLog;
                Engine.StatsChanged -= OnStats;
            };

            // 阈值滑条：拖动即时生效（Engine 的监督线程每 2s 读一次 Cfg）
            HotSlider.Value = Cfg.GpuHot;
            CoolSlider.Value = Cfg.GpuCool;
            HotValue.Text = Cfg.GpuHot + "%";
            CoolValue.Text = Cfg.GpuCool + "%";

            // 音频选项：模式 / 最大采样率 / 最大码率（投屏中改会重拉音频链）
            PcmSwitch.IsOn = Cfg.AudioMode != "aac";
            AudioRateBox.SelectedIndex = Cfg.AudioMaxRate == 44100 ? 1 : Cfg.AudioMaxRate == 48000 ? 2
                : Cfg.AudioMaxRate == 96000 ? 3 : Cfg.AudioMaxRate == 192000 ? 4 : 0;
            AudioKbpsBox.SelectedIndex = Cfg.AudioMaxKbps == 128 ? 0 : Cfg.AudioMaxKbps == 256 ? 2
                : Cfg.AudioMaxKbps == 320 ? 3 : 1;
            AudioKbpsBox.IsEnabled = !PcmSwitch.IsOn;
            _audioUiReady = true;

            // 实时占用进度条（按 GPU 3D 引擎占整卡）
            _gpuTimer = new DispatcherTimer { Interval = TimeSpan.FromSeconds(2) };
            _gpuTimer.Tick += (s2, e2) =>
            {
                double g = Engine.ReadGpu();
                if (g < 0) { GpuNow.Text = "读不到"; return; }
                GpuBar.Value = g;
                GpuNow.Text = ((int)g) + "%";
                GpuNow.Foreground = g >= Cfg.GpuHot
                    ? new SolidColorBrush(Color.FromArgb(255, 232, 90, 90))
                    : new SolidColorBrush(Color.FromArgb(255, 255, 255, 255));
            };
            _gpuTimer.Start();

            Append("就绪。点「开始投屏」启动采集服务。");

            // 上次可能没关就把默认输出留在虚拟声卡上了，这里照样认（要在填下拉框之前定好采集源）
            var curDef = DefaultAudioDevice.Current;
            if (curDef != null)
            {
                var all = AudioDevices.List();
                var d = all.Find(x => x.Id == curDef && x.IsVirtual);
                if (d != null)
                {
                    _speakerMode = true;
                    SelectRoute(true);
                    SpeakerHint.Text = "系统声音当前指向 " + d.Name + "，选回扬声器可恢复";
                    var cap = AudioDevices.FindVirtualCapture();
                    if (cap != null) Cfg.AudioDevice = cap.Id;
                }
                else SelectRoute(false);
            }

            _ = RefreshAudioSourcesAsync();

            // 命令行开关：-Start / --start / /start / -auto 都在启动后自动开始投屏
            bool autoStart = false;
            foreach (var a in Environment.GetCommandLineArgs())
            {
                string s = a.TrimStart('-', '/').ToLowerInvariant();
                if (s == "start" || s == "auto" || s == "autostart") autoStart = true;
            }
            if (autoStart)
            {
                Append("命令行参数 -Start：启动后自动开始投屏");
                StartBtn.Loaded += (s, e) => { Start_Click(null, null); };
            }
        }

        DispatcherTimer _gpuTimer;
        bool _fillingAudio;
        bool _audioUiReady;

        // ---------------- 声音来源 / 虚拟声卡 ----------------
        private async Task RefreshAudioSourcesAsync()
        {
            var list = await Task.Run(() => AudioDevices.List());
            _fillingAudio = true;
            try
            {
                AudioSourceBox.Items.Clear();
                AudioSourceBox.Items.Add(new ComboBoxItem { Content = "系统默认设备（回环）", Tag = "" });
                foreach (var e in list)
                {
                    string label = e.Display + (e.IsVirtual ? "  ★虚拟声卡" : "");
                    AudioSourceBox.Items.Add(new ComboBoxItem { Content = label, Tag = e.Id });
                }

                // 恢复上次选择
                int idx = 0;
                for (int i = 0; i < AudioSourceBox.Items.Count; i++)
                {
                    var it = (ComboBoxItem)AudioSourceBox.Items[i];
                    if ((string)it.Tag == (Cfg.AudioDevice ?? "")) { idx = i; break; }
                }
                AudioSourceBox.SelectedIndex = idx;
                Cfg.AudioDevice = (string)((ComboBoxItem)AudioSourceBox.Items[idx]).Tag;
            }
            finally { _fillingAudio = false; }

            bool vad = list.Exists(e => e.IsVirtual);
            var caps = list.FindAll(e => e.IsVirtual);
            VirtualStatus.Text = vad
                ? "✅ " + string.Join(" / ", caps.ConvertAll(c => c.Display))
                : "⚠ 未检测到虚拟声卡（VB-Cable / VoiceMeeter 等都没有）";
            InstallVadBtn.IsEnabled = !vad;
            UninstallVadBtn.IsEnabled = vad;
        }

        private void AudioSource_Changed(object sender, SelectionChangedEventArgs e)
        {
            if (_fillingAudio) return;
            var it = AudioSourceBox.SelectedItem as ComboBoxItem;
            if (it == null) return;
            Cfg.AudioDevice = (string)it.Tag;
            Cfg.AudioDirty = true;
            Append("音频采集源 → " + it.Content);
        }

        private async void AudioRefresh_Click(object sender, RoutedEventArgs e)
        {
            await RefreshAudioSourcesAsync();
        }

        private async void InstallVad_Click(object sender, RoutedEventArgs e)
        {
            InstallVadBtn.IsEnabled = false;
            UninstallVadBtn.IsEnabled = false;
            Append("开始安装虚拟声卡…（会弹一次 UAC，请点「是」）");
            bool ok = await VirtualAudio.InstallAsync();
            await RefreshAudioSourcesAsync();
            if (ok) Append("虚拟声卡可用：把默认输出切到 CABLE Input，采集源选 CABLE Output");
        }

        private async void UninstallVad_Click(object sender, RoutedEventArgs e)
        {
            var dlg = new ContentDialog
            {
                Title = "卸载虚拟声卡？",
                Content = "卸载后 CABLE Input / CABLE Output 会消失。如果你正把系统声音路由到它，声音会回到默认播放设备。",
                PrimaryButtonText = "卸载",
                CloseButtonText = "取消",
                DefaultButton = ContentDialogButton.Close,
                XamlRoot = this.Content.XamlRoot
            };
            if (await dlg.ShowAsync() != ContentDialogResult.Primary) return;

            InstallVadBtn.IsEnabled = false;
            UninstallVadBtn.IsEnabled = false;
            bool ok = await VirtualAudio.UninstallAsync();
            await RefreshAudioSourcesAsync();
            if (ok && Cfg.AudioDevice != "") Cfg.AudioDevice = "";
        }

        private void OpenSound_Click(object sender, RoutedEventArgs e)
        {
            VirtualAudio.OpenSoundSettings();
        }

        // ---------------- 声音输出去哪：电脑扬声器 / 虚拟音响 ----------------
        bool _speakerMode;          // true = 当前走虚拟音响（只有手机响）
        bool _fillingRoute;
        string _prevDefault;        // 切虚拟音响前的默认播放设备，切回来用

        private async void OutRoute_Changed(object sender, SelectionChangedEventArgs e)
        {
            if (_fillingRoute) return;
            var it = OutRouteBox.SelectedItem as ComboBoxItem;
            if (it == null) return;
            await ApplyRouteAsync((string)it.Tag == "virt");
        }

        async Task ApplyRouteAsync(bool virtualRoute)
        {
            if (virtualRoute)
            {
                if (!VirtualAudio.Installed)
                {
                    Append("还没有虚拟声卡，先装一个…（会弹 UAC）");
                    if (!await VirtualAudio.InstallAsync())
                    {
                        Append("虚拟声卡装不上，保持用扬声器");
                        SelectRoute(false);
                        return;
                    }
                    await RefreshAudioSourcesAsync();
                }

                var render = DefaultAudioDevice.FindVirtualRender();
                var capture = AudioDevices.FindVirtualCapture();
                if (render == null || capture == null)
                {
                    Append("没找到 CABLE Input / CABLE Output，装完可能需要重启一次");
                    SelectRoute(false);
                    return;
                }

                string cur = DefaultAudioDevice.Current;
                if (cur != null && cur != render.Id) _prevDefault = cur;

                if (!DefaultAudioDevice.SetDefaultRender(render.Id))
                {
                    Append("切换默认播放设备失败（可能被系统策略挡住）");
                    SelectRoute(false);
                    return;
                }

                Cfg.AudioDevice = capture.Id;
                Cfg.AudioDirty = true;
                SelectAudioSource(capture.Id);
                _speakerMode = true;
                SpeakerHint.Text = "系统声音只走手机（电脑静音）。关闭窗口会自动恢复：" + (_prevDefault ?? "原扬声器");
                Append("声音输出 → 虚拟音响（" + render.Name + "），采集 " + capture.Name);
            }
            else
            {
                bool ok = true;
                if (_speakerMode)
                    ok = _prevDefault != null && DefaultAudioDevice.SetDefaultRender(_prevDefault);

                Cfg.AudioDevice = "";
                Cfg.AudioDirty = true;
                SelectAudioSource("");
                _speakerMode = false;
                SpeakerHint.Text = ok
                    ? "系统声音回电脑扬声器，手机同时能听到（走回环采集）"
                    : "没记住原设备，请到 Windows 声音设置里手动选回扬声器";
                Append(ok ? "声音输出 → 电脑扬声器（手机同步回环采集）" : "原设备信息丢失，请在声音设置里手动切回");
            }
        }

        void SelectRoute(bool virtualRoute)
        {
            _fillingRoute = true;
            try { OutRouteBox.SelectedIndex = virtualRoute ? 1 : 0; }
            finally { _fillingRoute = false; }
        }

        void SelectAudioSource(string id)
        {
            _fillingAudio = true;
            try
            {
                for (int i = 0; i < AudioSourceBox.Items.Count; i++)
                {
                    var it = (ComboBoxItem)AudioSourceBox.Items[i];
                    if ((string)it.Tag == (id ?? "")) { AudioSourceBox.SelectedIndex = i; break; }
                }
            }
            finally { _fillingAudio = false; }
        }

        private void HotSlider_Changed(object sender, RangeBaseValueChangedEventArgs e)
        {
            if (HotValue == null) return;
            Cfg.GpuHot = (int)e.NewValue;
            HotValue.Text = Cfg.GpuHot + "%";
            if (CoolSlider != null && Cfg.GpuCool > Cfg.GpuHot - 10)
            {
                Cfg.GpuCool = Math.Max(10, Cfg.GpuHot - 10);
                if (Math.Abs(CoolSlider.Value - Cfg.GpuCool) > 0.5) CoolSlider.Value = Cfg.GpuCool;
                CoolValue.Text = Cfg.GpuCool + "%";
            }
        }

        private void CoolSlider_Changed(object sender, RangeBaseValueChangedEventArgs e)
        {
            if (CoolValue == null) return;
            int v = (int)e.NewValue;
            if (v > Cfg.GpuHot - 10) v = Math.Max(10, Cfg.GpuHot - 10);
            Cfg.GpuCool = v;
            CoolValue.Text = v + "%";
        }

        // ---------------- 日志 ----------------
        private void OnLog(string line)
        {
            DispatcherQueue.TryEnqueue(() => Append(line));
        }

        private void Append(string line)
        {
            _log.Add(line);
            if (_log.Count > MaxLogLines) _log.RemoveRange(0, _log.Count - MaxLogLines);
            LogList.ItemsSource = null;
            LogList.ItemsSource = _log;
            if (_log.Count > 0) LogList.ScrollIntoView(_log[_log.Count - 1]);
        }

        private void ClearLog_Click(object sender, RoutedEventArgs e)
        {
            _log.Clear();
            LogList.ItemsSource = null;
            LogList.ItemsSource = _log;
        }

        // ---------------- 统计 ----------------
        private void Pcm_Toggled(object sender, RoutedEventArgs e)
        {
            if (!_audioUiReady || AudioKbpsBox == null || AudioRateBox == null || PcmSwitch == null) return;
            AudioKbpsBox.IsEnabled = !PcmSwitch.IsOn;
            ApplyAudioUi();
        }

        private void AudioCaps_Changed(object sender, SelectionChangedEventArgs e)
        {
            if (!_audioUiReady) return;
            ApplyAudioUi();
        }

        private void ApplyAudioUi()
        {
            if (AudioRateBox.SelectedItem == null || AudioKbpsBox.SelectedItem == null || PcmSwitch == null) return;
            Cfg.AudioMode = PcmSwitch.IsOn ? "pcm" : "aac";
            Cfg.AudioMaxRate = int.Parse(((ComboBoxItem)AudioRateBox.SelectedItem).Tag.ToString());
            Cfg.AudioMaxKbps = int.Parse(((ComboBoxItem)AudioKbpsBox.SelectedItem).Tag.ToString());
            if (Engine.Running) Engine.ApplyAudio();
        }

        private void OnStats(StatSnapshot s)
        {
            DispatcherQueue.TryEnqueue(() =>
            {
                ValClients.Text = s.Clients.ToString();
                ValFps.Text = s.Fps + " fps";
                ValKbps.Text = s.Kbps + " kbps";
                ValDropped.Text = s.Dropped.ToString();
                ValAudio.Text = s.AudioKbps > 0
                    ? (s.AudioMode == "aac" ? "AAC·" : "PCM·") + (s.AudioRate >= 1000 ? (s.AudioRate / 1000.0).ToString("0.#") + "kHz·" : s.AudioRate + "Hz·") + s.AudioKbps + "kbps"
                    : "关";
                ValTotal.Text = s.TotalMb.ToString("F1") + " MB";
                ValLatency.Text = s.PhoneAlive ? s.PhoneE2eMs + " ms" : "—";
                ValRtt.Text = s.LatRttMs > 0 ? s.LatRttMs + " ms" : (s.PhoneAlive ? s.PhoneRttMs + " ms" : "—");

                if (s.Clients > 0)
                {
                    SetStatus("投屏中", Color.FromArgb(255, 59, 165, 93));
                }
                else if (_running)
                {
                    SetStatus("等待手机连接", Color.FromArgb(255, 214, 158, 46));
                }
            });
        }

        private void SetStatus(string text, Color color)
        {
            StatusText.Text = text;
            StatusDot.Fill = new SolidColorBrush(color);
        }

        // ---------------- 控制 ----------------
        private void LinkMode_Changed(object sender, SelectionChangedEventArgs e)
        {
            if (WlanPanel == null) return;
            bool wirelessOnly = LinkModeBox.SelectedIndex == 2;
            bool auto = LinkModeBox.SelectedIndex == 0;
            WlanPanel.Visibility = wirelessOnly || auto ? Visibility.Visible : Visibility.Collapsed;
            if (HintText != null)
                HintText.Text = wirelessOnly
                    ? "手机和电脑连同一个 Wi-Fi，填好 IP 和端口点「连接无线」即可"
                    : auto
                        ? "自动模式：插着 USB 调试线就走 USB，没插线再用下面的无线地址"
                        : "手机用 USB 连上电脑，打开「手机看电脑」App 即可";
        }

        private string WirelessAddr(out string err)
        {
            err = null;
            string ip = (WlanIpBox.Text ?? "").Trim();
            string port = (WlanPortBox.Text ?? "").Trim();
            if (ip.Length == 0) return "";
            if (port.Length == 0) { err = "填了 IP 就要填端口（无线调试界面上的端口）"; return null; }
            int p;
            if (!int.TryParse(port, out p) || p < 1 || p > 65535) { err = "端口不正确：" + port; return null; }
            return ip + ":" + p;
        }

        private async void Wireless_Click(object sender, RoutedEventArgs e)
        {
            Cfg.Adb = AdbBox.Text.Trim();
            string err;
            string addr = WirelessAddr(out err);
            if (addr == null)
            {
                Append(err);
                SetStatus(err, Color.FromArgb(255, 226, 106, 106));
                return;
            }
            WirelessBtn.IsEnabled = false;
            string msg = await Task.Run(() => Adb.ConnectWireless(Cfg.Adb, addr));
            WirelessBtn.IsEnabled = true;
            Cfg.SaveSettings();
            Append(msg);
            bool ok = addr.Length == 0 || msg.Contains("已连接");
            SetStatus(msg, ok ? Color.FromArgb(255, 82, 196, 126) : Color.FromArgb(255, 226, 106, 106));
        }

        private async void Start_Click(object sender, RoutedEventArgs e)
        {
            if (_running)
            {
                StartBtn.IsEnabled = false;
                StartBtn.Content = "停止中…";
                await Task.Run(() => StopEngine());
                return;
            }

            var ffmpeg = FfmpegBox.Text.Trim();
            if (!File.Exists(ffmpeg))
            {
                await ShowError("找不到 ffmpeg.exe", ffmpeg);
                return;
            }

            Cfg.Ffmpeg = ffmpeg;
            Cfg.Adb = AdbBox.Text.Trim();
            int linkIdx = LinkModeBox.SelectedIndex;
            if (linkIdx == 2)
            {
                string wlErr;
                string wlAddr = WirelessAddr(out wlErr);
                if (wlAddr == null) { await ShowError("无线调试地址不正确", wlErr); return; }
                if (wlAddr.Length == 0) { await ShowError("无线调试地址不正确", "选了无线连接就要填 IP 和端口"); return; }
                Cfg.LinkMode = "wireless";
                Cfg.Wireless = wlAddr;
            }
            else if (linkIdx == 0)
            {
                Cfg.LinkMode = "auto";
                if ((WlanIpBox.Text ?? "").Trim().Length > 0)
                {
                    string wlErr;
                    string wlAddr = WirelessAddr(out wlErr);
                    if (wlAddr == null) { await ShowError("无线调试地址不正确", wlErr); return; }
                    Cfg.Wireless = wlAddr ?? "";
                }
            }
            else
            {
                Cfg.LinkMode = "usb";
            }
            Cfg.SaveSettings();
            Cfg.Apk = InstallSwitch.IsOn ? ApkBox.Text.Trim() : null;
            Cfg.Fps = int.Parse(((ComboBoxItem)FpsBox.SelectedItem).Tag.ToString());
            Cfg.Qp = (int)QpSlider.Value;
            Cfg.QpP = Cfg.Qp + 2;
            Cfg.Codec = ((ComboBoxItem)CodecBox.SelectedItem).Tag.ToString();
            Cfg.Audio = AudioSwitch.IsOn;
            Cfg.AudioDevice = Cfg.AudioDevice ?? "";
            Cfg.Native = NativeSwitch.IsOn;
            Cfg.AutoEnc = AutoEncSwitch.IsOn;
            Cfg.PreferIgpu = IgpuSwitch.IsOn;
            Cfg.DrawMouse = MouseSwitch.IsOn;
            Cfg.Launch = LaunchSwitch.IsOn;
            Cfg.NoAdb = false;

            _running = true;
            StartBtn.Content = "停止投屏";
            SetStatus("启动中…", Color.FromArgb(255, 214, 158, 46));
            SetInputsEnabled(false);

            _worker = new Thread(() =>
            {
                try { Engine.Start(); }
                catch (Exception ex) { DispatcherQueue.TryEnqueue(() => Append("[错误] " + ex.Message)); }
                finally
                {
                    DispatcherQueue.TryEnqueue(() =>
                    {
                        _running = false;
                        StartBtn.Content = "开始投屏";
                        StartBtn.IsEnabled = true;
                        SetStatus("已停止", Color.FromArgb(255, 120, 120, 120));
                        SetInputsEnabled(true);
                    });
                }
            });
            _worker.IsBackground = true;
            _worker.Start();
        }

        private void StopEngine()
        {
            Engine.Running = false;
            var w = _worker;
            if (w != null && w.IsAlive) w.Join(4000);
        }

        private void SetInputsEnabled(bool on)
        {
            FpsBox.IsEnabled = on;
            CodecBox.IsEnabled = on;
            QpSlider.IsEnabled = on;
            AudioSwitch.IsEnabled = on;
            MouseSwitch.IsEnabled = on;
            LaunchSwitch.IsEnabled = on;
            InstallSwitch.IsEnabled = on;
            FfmpegBox.IsEnabled = on;
            AdbBox.IsEnabled = on;
            WlanIpBox.IsEnabled = on;
            WlanPortBox.IsEnabled = on;
            WirelessBtn.IsEnabled = on;
            LinkModeBox.IsEnabled = on;
            ApkBox.IsEnabled = on;
        }

        private async Task ShowError(string title, string message)
        {
            var dlg = new ContentDialog
            {
                Title = title,
                Content = message,
                CloseButtonText = "好",
                XamlRoot = this.Content.XamlRoot
            };
            await dlg.ShowAsync();
        }

        private void Qp_ValueChanged(object sender, RangeBaseValueChangedEventArgs e)
        {
            if (QpText != null) QpText.Text = "QP " + (int)e.NewValue;
        }
    }
}
