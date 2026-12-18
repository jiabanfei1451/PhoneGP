using System;
using System.IO;
using System.Net;
using System.Net.Sockets;
using System.Threading;

namespace PhoneGP.Core
{
    
    // 时钟对齐：手机连上 9004 发 8 字节本机毫秒，服务端原样回声 + 8 字节服务端毫秒。
    // 手机据 RTT 算出时钟偏移，从而能用每帧时间戳实时显示端到端延迟。
    internal class SyncServer
    {
        TcpListener _l;
        volatile bool _run;
        readonly int _port;

        public SyncServer(int port)
        {
            _port = port;
        }

        public void Start()
        {
            try { _l = NetUtil.Listen(IPAddress.Loopback, _port); }
            catch (Exception ex) { Diag.Say("时钟端口启动失败: " + ex.Message); return; }
            _run = true;
            Thread t = new Thread(Loop);
            t.IsBackground = true;
            t.Name = "syncsrv";
            t.Start();
        }

        void Loop()
        {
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
                    byte[] b = new byte[8];
                    while (true)
                    {
                        ReadFully(s, b, 8);
                        long ms = (long)(DateTime.UtcNow - new DateTime(1970, 1, 1)).TotalMilliseconds;
                        byte[] r = new byte[16];
                        Array.Copy(b, 0, r, 0, 8);
                        for (int i = 0; i < 8; i++) r[8 + i] = (byte)(ms >> (56 - i * 8));
                        s.Write(r, 0, 16);
                        s.Flush();
                    }
                }
            }
            catch { }
        }

        static void ReadFully(Stream s, byte[] b, int n)
        {
            int off = 0;
            while (off < n)
            {
                int r = s.Read(b, off, n - off);
                if (r <= 0) throw new IOException("eof");
                off += r;
            }
        }

        public void Stop()
        {
            _run = false;
            try { _l.Stop(); } catch { }
        }
    }
}
