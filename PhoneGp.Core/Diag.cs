using System;
using System.IO;

namespace PhoneGP.Core
{
    public static class Diag
    {
        public static event Action<string> Logged;

        static readonly object _lock = new object();
        static bool _fileOff;
        static string _logFile;

        /// <summary>桌面版常驻后台时没有控制台，顺手留一份滚动日志，出问题能查。</summary>
        public static string LogFile
        {
            get
            {
                if (_logFile != null) return _logFile;
                try
                {
                    string dir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.CommonApplicationData), "PhoneGP");
                    Directory.CreateDirectory(dir);
                    _logFile = Path.Combine(dir, "engine.log");
                }
                catch { _logFile = ""; _fileOff = true; }
                return _logFile;
            }
        }

        static void ToFile(string s)
        {
            if (_fileOff) return;
            try
            {
                string f = LogFile;
                if (string.IsNullOrEmpty(f)) return;
                lock (_lock)
                {
                    try
                    {
                        var fi = new FileInfo(f);
                        if (fi.Exists && fi.Length > 4 * 1024 * 1024)
                        {
                            string old = f + ".1";
                            try { if (File.Exists(old)) File.Delete(old); } catch { }
                            try { File.Move(f, old); } catch { }
                        }
                    }
                    catch { }
                    File.AppendAllText(f, DateTime.Now.ToString("MM-dd HH:mm:ss  ") + s + "\r\n");
                }
            }
            catch { _fileOff = true; }
        }

        public static void Say(string s)
        {
            try { Console.Out.WriteLine(s); } catch { }
            ToFile(s);
            var h = Logged;
            if (h != null) { try { h(s); } catch { } }
        }

        static string _keyFile;

        public static string KeyFile
        {
            get
            {
                if (_keyFile != null) return _keyFile;
                try
                {
                    string dir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.CommonApplicationData), "PhoneGP");
                    Directory.CreateDirectory(dir);
                    _keyFile = Path.Combine(dir, "keys.log");
                }
                catch { _keyFile = ""; }
                return _keyFile;
            }
        }

        /// <summary>键盘事件单独记一份，排查"按下有、抬起没有"这类问题用。</summary>
        public static void Key(string s)
        {
            try
            {
                string f = KeyFile;
                if (string.IsNullOrEmpty(f)) return;
                lock (_lock)
                {
                    try
                    {
                        var fi = new FileInfo(f);
                        if (fi.Exists && fi.Length > 1024 * 1024)
                        {
                            try { if (File.Exists(f + ".1")) File.Delete(f + ".1"); } catch { }
                            try { File.Move(f, f + ".1"); } catch { }
                        }
                    }
                    catch { }
                    File.AppendAllText(f, DateTime.Now.ToString("HH:mm:ss.fff") + "  " + s + "\r\n");
                }
            }
            catch { }
        }
    }
}