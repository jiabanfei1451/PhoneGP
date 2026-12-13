using System;
using System.Globalization;
using System.IO;
using System.Net;
using System.Net.Sockets;
using System.Text;
using System.Threading;

namespace PhoneGP.Core
{
    /// <summary>
    /// 延迟回传（TCP 9014，走 adb reverse）：
    ///   手机 → 电脑：每秒一行 "S e2e=13 net=1 dec=6 rtt=2 fps=59 drop=35"
    ///   电脑 → 手机：每秒一行 "P &lt;服务端毫秒&gt;"，手机回 "A &lt;毫秒&gt;"，据此算 PC→手机 RTT
    /// </summary>
    internal class LatencyServer
    {
        public class Snapshot
        {
            public int E2eMs, NetMs, DecMs, PhoneRttMs, Fps, Drop, PcRttMs;
            public DateTime LastSeen = DateTime.MinValue;
        }

        static readonly object _lock = new object();
        static Snapshot _snap = new Snapshot();

        /// <summary>最近一次手机上报；超过 5 秒没更新视为无手机端数据。</summary>
        public static Snapshot Current
        {
            get { lock (_lock) { return _snap; } }
        }

        public static bool PhoneAlive
        {
            get { lock (_lock) { return (DateTime.UtcNow - _snap.LastSeen).TotalSeconds < 5; } }
        }

        readonly int _port;
        TcpListener _l;
        volatile bool _run;

        public LatencyServer(int port) { _port = port; }

        public void Start()
        {
            _run = true;
            Thread t = new Thread(AcceptLoop);
            t.IsBackground = true;
            t.Name = "latencysrv";
            t.Start();
        }

        void AcceptLoop()
        {
            try { _l = NetUtil.Listen(IPAddress.Loopback, _port); }
            catch (Exception ex) { Diag.Say("延迟端口启动失败: " + ex.Message); return; }
            while (_run)
            {
                try
                {
                    TcpClient c = _l.AcceptTcpClient();
                    Thread t = new Thread(delegate() { Serve(c); });
                    t.IsBackground = true;
                    t.Start();
                }
                catch
                {
                    if (!_run) return;
                    Thread.Sleep(50);
                }
            }
        }

        static void Serve(TcpClient c)
        {
            try
            {
                using (c)
                {
                    c.NoDelay = true;
                    NetworkStream s = c.GetStream();
                    StreamReader rd = new StreamReader(s, Encoding.UTF8);
                    byte[] greeting = Encoding.UTF8.GetBytes("PGP-LAT1\n");
                    s.Write(greeting, 0, greeting.Length);

                    DateTime lastProbe = DateTime.MinValue;
                    while (true)
                    {
                        // 每秒发一次 RTT 探测；同时读取手机上报（阻塞读，靠对方每秒都有数据推进）
                        if ((DateTime.UtcNow - lastProbe).TotalMilliseconds >= 1000)
                        {
                            lastProbe = DateTime.UtcNow;
                            long ms = (long)(DateTime.UtcNow - new DateTime(1970, 1, 1)).TotalMilliseconds;
                            byte[] p = Encoding.UTF8.GetBytes("P " + ms + "\n");
                            s.Write(p, 0, p.Length);
                            s.Flush();
                        }

                        string line = rd.ReadLine();
                        if (line == null) return;
                        Parse(line);
                    }
                }
            }
            catch { }
        }

        static void Parse(string line)
        {
            if (line.Length == 0) return;
            if (line[0] == 'S')
            {
                Snapshot n = new Snapshot();
                string[] parts = line.Split(' ');
                for (int i = 1; i < parts.Length; i++)
                {
                    int eq = parts[i].IndexOf('=');
                    if (eq <= 0) continue;
                    string k = parts[i].Substring(0, eq);
                    int v;
                    if (!int.TryParse(parts[i].Substring(eq + 1), NumberStyles.Integer, CultureInfo.InvariantCulture, out v)) continue;
                    switch (k)
                    {
                        case "e2e": n.E2eMs = v; break;
                        case "net": n.NetMs = v; break;
                        case "dec": n.DecMs = v; break;
                        case "rtt": n.PhoneRttMs = v; break;
                        case "fps": n.Fps = v; break;
                        case "drop": n.Drop = v; break;
                    }
                }
                n.LastSeen = DateTime.UtcNow;
                lock (_lock)
                {
                    n.PcRttMs = _snap.PcRttMs;
                    _snap = n;
                }
            }
            else if (line.Length > 2 && line[0] == 'A')
            {
                long ts;
                if (!long.TryParse(line.Substring(2).Trim(), NumberStyles.Integer, CultureInfo.InvariantCulture, out ts)) return;
                long now = (long)(DateTime.UtcNow - new DateTime(1970, 1, 1)).TotalMilliseconds;
                int rtt = (int)(now - ts);
                if (rtt < 0 || rtt > 5000) return;
                lock (_lock)
                {
                    // 平滑一下，别让单次调度抖动跳来跳去
                    _snap.PcRttMs = _snap.PcRttMs == 0 ? rtt : (_snap.PcRttMs * 3 + rtt) / 4;
                }
            }
        }

        public void Stop()
        {
            _run = false;
            try { if (_l != null) _l.Stop(); } catch { }
        }
    }
}
