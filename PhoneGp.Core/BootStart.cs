using System;
using System.Diagnostics;
using System.IO;
using System.Runtime.InteropServices;
using System.Security.Principal;
using System.Text;
using System.Threading;

namespace PhoneGP.Core
{
    /// <summary>
    /// 开机自启（登录前）：注册一个 SYSTEM 计划任务（AtStartup），开机后不用登录就在 session 0
    /// 常驻一个守护进程；一旦出现可交互的登录会话，就把 PhoneGP.Desktop.exe 拉进那个会话并
    /// 自动开始投屏。这样既不依赖「登录时启动」的 Run 键，也不需要用户手动点开始。
    /// </summary>
    public static class BootStart
    {
        public const string TaskName = "PhoneGP 开机自启";
        public const string WatchLog = @"C:\ProgramData\PhoneGP\bootwatch.log";

        static string Schtasks { get { return Path.Combine(Environment.SystemDirectory, "schtasks.exe"); } }

        public static bool IsAdmin()
        {
            try
            {
                using (WindowsIdentity id = WindowsIdentity.GetCurrent())
                    return new WindowsPrincipal(id).IsInRole(WindowsBuiltInRole.Administrator);
            }
            catch { return false; }
        }

        public static bool IsInstalled()
        {
            try
            {
                string o, e;
                return RunSchtasks("/Query /TN \"" + TaskName + "\"", out o, out e) == 0;
            }
            catch { return false; }
        }

        static int RunSchtasks(string args, out string stdout, out string stderr)
        {
            stdout = stderr = "";
            try
            {
                var psi = new ProcessStartInfo(Schtasks, args)
                {
                    CreateNoWindow = true,
                    UseShellExecute = false,
                    RedirectStandardOutput = true,
                    RedirectStandardError = true,
                    StandardOutputEncoding = Encoding.UTF8,
                    StandardErrorEncoding = Encoding.UTF8
                };
                using (var p = Process.Start(psi))
                {
                    stdout = p.StandardOutput.ReadToEnd();
                    stderr = p.StandardError.ReadToEnd();
                    if (!p.WaitForExit(15000)) { try { p.Kill(true); } catch { } return -1; }
                    return p.ExitCode;
                }
            }
            catch (Exception ex) { stderr = ex.Message; return -1; }
        }

        static string Tail(string s, int n = 400)
        {
            if (string.IsNullOrEmpty(s)) return "";
            s = s.Replace("\r", " ").Replace("\n", " ").Trim();
            return s.Length <= n ? s : s.Substring(s.Length - n);
        }

        /// <summary>注册开机自启。cliExe = PhoneGp.Cli.exe（守护），日志返回给 UI 直接显示。</summary>
        public static string Create(string cliExe, string cliArgs = "--bootwatch")
        {
            if (!File.Exists(cliExe)) return "找不到 " + cliExe;
            if (!IsAdmin()) return "需要管理员权限：请以管理员身份运行本程序后再开启";

            string xml = string.Format(TaskXml,
                XmlEsc(cliExe), XmlEsc(cliArgs ?? ""), XmlEsc(Path.GetDirectoryName(cliExe)));
            string tmp = Path.Combine(Path.GetTempPath(), "phonegp_boot_task.xml");
            try { File.WriteAllText(tmp, xml, new UnicodeEncoding(false, true)); }
            catch (Exception ex) { return "写任务定义失败：" + ex.Message; }

            string o, e;
            int code = RunSchtasks("/Create /TN \"" + TaskName + "\" /XML \"" + tmp + "\" /F", out o, out e);
            try { File.Delete(tmp); } catch { }

            if (code == 0)
                return "已注册开机自启（SYSTEM 计划任务 · 高优先级 · 开机 3 秒后启动，不需要登录）";
            return "注册失败(" + code + ")：" + Tail(string.IsNullOrWhiteSpace(e) ? o : e);
        }

        public static string Delete()
        {
            if (!IsAdmin()) return "需要管理员权限：请以管理员身份运行本程序再关闭";
            string o, e;
            int code = RunSchtasks("/Delete /TN \"" + TaskName + "\" /F", out o, out e);
            if (code == 0) return "已取消开机自启";
            return "取消失败(" + code + ")：" + Tail(string.IsNullOrWhiteSpace(e) ? o : e);
        }

        static string XmlEsc(string s)
        {
            if (s == null) return "";
            return s.Replace("&", "&amp;").Replace("<", "&lt;").Replace(">", "&gt;").Replace("\"", "&quot;");
        }

        const string TaskXml =
@"<?xml version=""1.0"" encoding=""UTF-16""?>
<Task version=""1.2"" xmlns=""http://schemas.microsoft.com/windows/2004/02/mit/task"">
  <RegistrationInfo>
    <Author>PhoneGP</Author>
    <Description>手机看电脑：开机自启（登录前，SYSTEM 级）</Description>
  </RegistrationInfo>
  <Triggers>
    <BootTrigger>
      <Enabled>true</Enabled>
      <Delay>PT3S</Delay>
    </BootTrigger>
  </Triggers>
  <Principals>
    <Principal id=""Author"">
      <UserId>S-1-5-18</UserId>
      <RunLevel>HighestAvailable</RunLevel>
    </Principal>
  </Principals>
  <Settings>
    <MultipleInstancesPolicy>IgnoreNew</MultipleInstancesPolicy>
    <DisallowStartIfOnBatteries>false</DisallowStartIfOnBatteries>
    <StopIfGoingOnBatteries>false</StopIfGoingOnBatteries>
    <AllowHardTerminate>true</AllowHardTerminate>
    <StartWhenAvailable>true</StartWhenAvailable>
    <RunOnlyIfNetworkAvailable>false</RunOnlyIfNetworkAvailable>
    <IdleSettings>
      <StopOnIdleEnd>false</StopOnIdleEnd>
      <RestartOnIdle>false</RestartOnIdle>
    </IdleSettings>
    <AllowStartOnDemand>true</AllowStartOnDemand>
    <Enabled>true</Enabled>
    <Hidden>false</Hidden>
    <RunOnlyIfIdle>false</RunOnlyIfIdle>
    <WakeToRun>false</WakeToRun>
    <ExecutionTimeLimit>PT0S</ExecutionTimeLimit>
    <Priority>1</Priority>
    <RestartOnFailure>
      <Interval>PT1M</Interval>
      <Count>3</Count>
    </RestartOnFailure>
  </Settings>
  <Actions Context=""Author"">
    <Exec>
      <Command>{0}</Command>
      <Arguments>{1}</Arguments>
      <WorkingDirectory>{2}</WorkingDirectory>
    </Exec>
  </Actions>
</Task>";

        // ---------------- 守护：等有登录会话，把投屏拉进去 ----------------

        public static void Log(string s)
        {
            try
            {
                Directory.CreateDirectory(Path.GetDirectoryName(WatchLog));
                File.AppendAllText(WatchLog, DateTime.Now.ToString("yyyy-MM-dd HH:mm:ss  ") + s + "\r\n");
            }
            catch { }
        }

        /// <summary>读“真实用户”的虚拟显示器策略（守护进程是 SYSTEM，自己没设置）。</summary>
        public static string ReadVdMode()
        {
            try
            {
                string best = null;
                DateTime bt = DateTime.MinValue;
                foreach (string d in Directory.GetDirectories(@"C:\Users"))
                {
                    string f = Path.Combine(d, @"AppData\Roaming\PhoneGP\settings.ini");
                    if (!File.Exists(f)) continue;
                    DateTime t = File.GetLastWriteTime(f);
                    if (t > bt) { bt = t; best = f; }
                }
                if (best == null) return "always";
                string[] lines = File.ReadAllLines(best);
                foreach (string raw in lines)
                {
                    string l = raw.Trim();
                    if (l.StartsWith("virtual_display_mode=", StringComparison.OrdinalIgnoreCase))
                    {
                        string v = l.Substring(l.IndexOf('=') + 1).Trim().ToLowerInvariant();
                        if (v == "auto" || v == "never" || v == "always") return v;
                    }
                }
                foreach (string raw in lines)
                {
                    string l = raw.Trim();
                    if (l.StartsWith("virtual_display=", StringComparison.OrdinalIgnoreCase))
                    {
                        string v = l.Substring(l.IndexOf('=') + 1).Trim().ToLowerInvariant();
                        if (v == "0" || v == "false" || v == "off") return "never";
                        return "always";
                    }
                }
            }
            catch { }
            return "always";
        }

        /// <summary>
        /// 开机守护（session 0 常驻）：
        /// 1) 还没登录 → 把「登录界面采集」拉进 session 1 的 winlogon 安全桌面（SYSTEM 身份），
        ///    这样手机在输密码之前就能看到登录界面、还能用键盘层把密码打进去；
        /// 2) 有人登录了 → 收掉登录界面采集，把正常投屏窗口拉进用户桌面。
        /// </summary>
        public static void WatchLoop(string desktopExe, string desktopArgs, string cliExe)
        {
            Log("bootwatch start  desktop=" + desktopExe + "  session=" + CurrentSessionId());
            uint launchedGui = uint.MaxValue;
            uint launchedLogon = uint.MaxValue;
            int loop = 0;
            string vdMode = ReadVdMode();
            while (true)
            {
                try
                {
                    uint sid = WTSGetActiveConsoleSessionId();
                    if (sid == 0xFFFFFFFFu) { Thread.Sleep(2000); continue; }

                    if (loop++ % 20 == 0) vdMode = ReadVdMode();   // 用户改过设置就跟上（每 20 轮读一次）
                    if (vdMode != "never" && !DisplaySetup.HasMonitorDevice())
                    {
                        string vd = DisplaySetup.Ensure(12000, vdMode == "always");
                        Log("[display] " + vd);
                    }

                    bool loggedIn = HasUserToken(sid);

                    if (loggedIn)
                    {
                        // 收掉登录界面采集（它占着 9000 等端口）
                        if (CaptureAlive()) { StopCapture(); Log("已收掉登录界面采集"); }
                        launchedLogon = uint.MaxValue;

                        if (RunningIn(sid))
                        {
                            if (launchedGui != sid) { Log("session " + sid + " 已有投屏进程，接管监视"); launchedGui = sid; }
                            Thread.Sleep(3000);
                            continue;
                        }
                        if (launchedGui == sid) { Thread.Sleep(5000); continue; }   // 用户自己关了，不再强拉

                        if (LaunchInto(sid, desktopExe, desktopArgs)) { launchedGui = sid; Thread.Sleep(5000); }
                        else Thread.Sleep(3000);
                    }
                    else
                    {
                        // 登录界面（没人登录）：拉一个无窗口的采集进程到 winlogon 桌面
                        if (RunningIn(sid))
                        {
                            // 上一位用户的投屏还在 → 先收掉，不然 9000 等端口冲突
                            foreach (var p in Process.GetProcessesByName("PhoneGP.Desktop"))
                            {
                                try { if ((uint)p.SessionId == sid) p.Kill(true); } catch { }
                            }
                            Thread.Sleep(3000);
                            continue;
                        }
                        if (CaptureAlive())
                        {
                            if (launchedLogon != sid) launchedLogon = sid;
                            Thread.Sleep(3000);
                            continue;
                        }
                        if (launchedLogon == sid && !CaptureAlive())
                        {
                            // 掉了就重来
                            launchedLogon = uint.MaxValue;
                        }
                        if (LaunchOnWinlogon(sid, cliExe, "--screen"))
                        {
                            Log("已把登录界面采集拉进 session " + sid + " 的 winlogon 桌面");
                            launchedLogon = sid;
                            Thread.Sleep(4000);
                        }
                        else Thread.Sleep(3000);
                    }
                }
                catch (Exception ex) { Log("watch err: " + ex.Message); Thread.Sleep(3000); }
            }
        }

        public static bool HasUserToken(uint sid)
        {
            IntPtr t = IntPtr.Zero;
            if (!WTSQueryUserToken(sid, out t)) return false;
            CloseHandle(t);
            return true;
        }

        public static uint ConsoleSession() { return WTSGetActiveConsoleSessionId(); }

        static uint CurrentSessionId()
        {
            try { using (var p = Process.GetCurrentProcess()) return (uint)p.SessionId; }
            catch { return 0; }
        }

        static bool RunningIn(uint sid)
        {
            try
            {
                foreach (var p in Process.GetProcessesByName("PhoneGP.Desktop"))
                {
                    try { if ((uint)p.SessionId == sid) return true; }
                    catch { }
                }
            }
            catch { }
            return false;
        }

        // ---------------- 登录界面采集进程的 PID 记录 ----------------

        public const string CapturePidFile = @"C:\ProgramData\PhoneGP\capture.pid";

        public static void WriteCapturePid()
        {
            try
            {
                Directory.CreateDirectory(Path.GetDirectoryName(CapturePidFile));
                File.WriteAllText(CapturePidFile, Process.GetCurrentProcess().Id.ToString());
            }
            catch { }
        }

        public static void ClearCapturePid()
        {
            try { if (File.Exists(CapturePidFile)) File.Delete(CapturePidFile); } catch { }
        }

        static int ReadCapturePid()
        {
            try
            {
                if (!File.Exists(CapturePidFile)) return 0;
                return int.Parse(File.ReadAllText(CapturePidFile).Trim());
            }
            catch { return 0; }
        }

        public static bool CaptureAlive()
        {
            int pid = ReadCapturePid();
            if (pid <= 0) return false;
            try
            {
                var p = Process.GetProcessById(pid);
                if (p.HasExited) return false;
                return p.ProcessName.ToLowerInvariant().StartsWith("phonegp");
            }
            catch { return false; }
        }

        static void StopCapture()
        {
            int pid = ReadCapturePid();
            if (pid <= 0) { ClearCapturePid(); return; }
            try
            {
                var p = Process.GetProcessById(pid);
                try { p.Kill(true); } catch { }
                try { p.WaitForExit(3000); } catch { }
            }
            catch { }
            ClearCapturePid();
            Thread.Sleep(1500);
        }

        /// <summary>把进程拉进 session 的 winlogon 安全桌面（SYSTEM token，从 winlogon.exe 复制）。</summary>
        public static bool LaunchOnWinlogon(uint sid, string exe, string args)
        {
            if (!File.Exists(exe)) { Log("找不到 " + exe); return false; }
            EnablePriv("SeDebugPrivilege");
            EnablePriv("SeAssignPrimaryTokenPrivilege");
            EnablePriv("SeIncreaseQuotaPrivilege");

            int pid = 0;
            foreach (var p in Process.GetProcessesByName("winlogon"))
            {
                try { if ((uint)p.SessionId == sid) { pid = p.Id; break; } } catch { }
            }
            if (pid == 0) { Log("session " + sid + " 里没有 winlogon.exe"); return false; }

            IntPtr hProc = OpenProcess(0x1000 /* PROCESS_QUERY_LIMITED_INFORMATION */, false, pid);
            if (hProc == IntPtr.Zero) { Log("OpenProcess(winlogon) 失败 " + Marshal.GetLastWin32Error()); return false; }

            IntPtr hTok = IntPtr.Zero, hDup = IntPtr.Zero;
            IntPtr env = IntPtr.Zero;
            try
            {
                if (!OpenProcessToken(hProc, 0x0002 /*TOKEN_DUPLICATE*/ | 0x0008 /*TOKEN_QUERY*/, out hTok))
                { Log("OpenProcessToken 失败 " + Marshal.GetLastWin32Error()); return false; }

                if (!DuplicateTokenEx(hTok, 0xF01FF /*TOKEN_ALL_ACCESS*/, IntPtr.Zero, 2 /*SecurityImpersonation*/, 1 /*TokenPrimary*/, out hDup))
                { Log("DuplicateTokenEx 失败 " + Marshal.GetLastWin32Error()); return false; }

                CreateEnvironmentBlock(out env, hDup, false);
                var si = new STARTUPINFO();
                si.cb = Marshal.SizeOf(typeof(STARTUPINFO));
                si.lpDesktop = @"winsta0\winlogon";
                string cmd = "\"" + exe + "\" " + (args ?? "");
                PROCESS_INFORMATION pi;
                bool ok = CreateProcessAsUser(hDup, exe, cmd, IntPtr.Zero, IntPtr.Zero, false,
                    0x00000400, env, Path.GetDirectoryName(exe), ref si, out pi);
                if (ok) { CloseHandle(pi.hProcess); CloseHandle(pi.hThread); return true; }
                Log("CreateProcessAsUser(winlogon) 失败 " + Marshal.GetLastWin32Error());
                return false;
            }
            finally
            {
                if (env != IntPtr.Zero) DestroyEnvironmentBlock(env);
                if (hDup != IntPtr.Zero) CloseHandle(hDup);
                if (hTok != IntPtr.Zero) CloseHandle(hTok);
                CloseHandle(hProc);
            }
        }

        static void EnablePriv(string name)
        {
            IntPtr tok = IntPtr.Zero;
            try
            {
                if (!OpenProcessToken(GetCurrentProcess(), 0x0020 /*TOKEN_ADJUST_PRIVILEGES*/ | 0x0008 /*TOKEN_QUERY*/, out tok)) return;
                LUID luid;
                if (!LookupPrivilegeValue(null, name, out luid)) return;
                TP tk = new TP();
                tk.Count = 1;
                tk.Luid = luid;
                tk.Attributes = 0x00000002; // SE_PRIVILEGE_ENABLED
                AdjustTokenPrivileges(tok, false, ref tk, 0, IntPtr.Zero, IntPtr.Zero);
            }
            catch { }
            finally { if (tok != IntPtr.Zero) CloseHandle(tok); }
        }

        static bool LaunchInto(uint sid, string exe, string args)
        {
            if (!File.Exists(exe)) { Log("找不到 " + exe); return false; }
            IntPtr tok = IntPtr.Zero;
            if (!WTSQueryUserToken(sid, out tok))
            {
                uint err = (uint)Marshal.GetLastWin32Error();
                if (err != 1008) // ERROR_NO_TOKEN：登录界面还没人登录，正常
                    Log("WTSQueryUserToken(" + sid + ") 失败 " + err);
                return false;
            }

            IntPtr env = IntPtr.Zero;
            try
            {
                CreateEnvironmentBlock(out env, tok, false);
                var si = new STARTUPINFO();
                si.cb = Marshal.SizeOf(typeof(STARTUPINFO));
                si.lpDesktop = @"winsta0\default";
                string cmd = "\"" + exe + "\" " + (args ?? "");
                PROCESS_INFORMATION pi;
                bool ok = CreateProcessAsUser(tok, exe, cmd, IntPtr.Zero, IntPtr.Zero, false,
                    0x00000400 /* CREATE_UNICODE_ENVIRONMENT */, env, Path.GetDirectoryName(exe), ref si, out pi);
                if (ok)
                {
                    Log("已把投屏拉进 session " + sid + "  pid=" + pi.dwProcessId);
                    CloseHandle(pi.hProcess); CloseHandle(pi.hThread);
                    return true;
                }
                Log("CreateProcessAsUser 失败 " + Marshal.GetLastWin32Error());
                return false;
            }
            finally
            {
                if (env != IntPtr.Zero) DestroyEnvironmentBlock(env);
                CloseHandle(tok);
            }
        }

        [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Unicode)]
        struct STARTUPINFO
        {
            public int cb;
            public string lpReserved;
            public string lpDesktop;
            public string lpTitle;
            public int dwX, dwY, dwXSize, dwYSize, dwXCountChars, dwYCountChars, dwFillAttribute, dwFlags;
            public short wShowWindow, cbReserved2;
            public IntPtr lpReserved2, hStdInput, hStdOutput, hStdError;
        }

        [StructLayout(LayoutKind.Sequential)]
        struct PROCESS_INFORMATION { public IntPtr hProcess, hThread; public int dwProcessId, dwThreadId; }

        [StructLayout(LayoutKind.Sequential)]
        struct LUID { public int LowPart; public int HighPart; }

        [StructLayout(LayoutKind.Sequential)]
        struct TP { public int Count; public LUID Luid; public int Attributes; }

        [DllImport("kernel32.dll")]
        static extern IntPtr GetCurrentProcess();

        [DllImport("kernel32.dll", SetLastError = true)]
        static extern IntPtr OpenProcess(int access, bool inherit, int pid);

        [DllImport("advapi32.dll", SetLastError = true)]
        static extern bool OpenProcessToken(IntPtr hProcess, int access, out IntPtr phToken);

        [DllImport("advapi32.dll", SetLastError = true)]
        static extern bool DuplicateTokenEx(IntPtr hExistingToken, int access, IntPtr tokenAttr,
            int impersonationLevel, int tokenType, out IntPtr phNewToken);

        [DllImport("advapi32.dll", SetLastError = true, CharSet = CharSet.Unicode)]
        static extern bool LookupPrivilegeValue(string system, string name, out LUID luid);

        [DllImport("advapi32.dll", SetLastError = true)]
        static extern bool AdjustTokenPrivileges(IntPtr hToken, bool disableAll, ref TP newState,
            int bufferLength, IntPtr prevState, IntPtr returnLength);

        [DllImport("kernel32.dll")]
        static extern uint WTSGetActiveConsoleSessionId();

        [DllImport("wtsapi32.dll", SetLastError = true)]
        static extern bool WTSQueryUserToken(uint sessionId, out IntPtr phToken);

        [DllImport("userenv.dll", SetLastError = true)]
        static extern bool CreateEnvironmentBlock(out IntPtr lpEnvironment, IntPtr hToken, bool bInherit);

        [DllImport("userenv.dll", SetLastError = true)]
        static extern bool DestroyEnvironmentBlock(IntPtr lpEnvironment);

        [DllImport("advapi32.dll", SetLastError = true, CharSet = CharSet.Unicode)]
        static extern bool CreateProcessAsUser(IntPtr hToken, string lpApplicationName, string lpCommandLine,
            IntPtr lpProcessAttributes, IntPtr lpThreadAttributes, bool bInheritHandles, uint dwCreationFlags,
            IntPtr lpEnvironment, string lpCurrentDirectory, ref STARTUPINFO lpStartupInfo,
            out PROCESS_INFORMATION lpProcessInformation);

        [DllImport("kernel32.dll", SetLastError = true)]
        static extern bool CloseHandle(IntPtr hObject);
    }
}
