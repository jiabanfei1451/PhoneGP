using System;
using System.Runtime.InteropServices;
using System.Threading;

namespace PhoneGP.Core
{
    /// <summary>
    /// 往指定播放端点塞一小段正弦音，用来验证「虚拟声卡通路」是否闭合成环：
    /// 往 CABLE Input 放，手机端应该能从 CABLE Output 采到。
    /// </summary>
    public static class AudioTone
    {
        [ComImport, Guid("BCDE0395-E52F-467C-8E3D-C4579291692E")]
        class MMDeviceEnumeratorComObject { }

        [ComImport, Guid("A95664D2-9614-4F35-A746-DE8DB63617E6"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
        interface IMMDeviceEnumerator
        {
            int EnumAudioEndpoints(int dataFlow, int stateMask, out IntPtr devices);
            int GetDefaultAudioEndpoint(int dataFlow, int role, out IntPtr device);
            int GetDevice([MarshalAs(UnmanagedType.LPWStr)] string id, out IntPtr device);
        }

        [ComImport, Guid("D666063F-1587-4E43-81F1-B948E807363F"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
        interface IMMDevice
        {
            int Activate(ref Guid iid, int clsCtx, IntPtr activationParams, [MarshalAs(UnmanagedType.IUnknown)] out object iface);
            int OpenPropertyStore(int access, out IntPtr props);
            int GetId([MarshalAs(UnmanagedType.LPWStr)] out string id);
        }

        [ComImport, Guid("1CB9AD4C-DBFA-4C32-B178-C2F568A703B2"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
        interface IAudioClient
        {
            int Initialize(int shareMode, int streamFlags, long bufferDuration, long periodicity, IntPtr format, IntPtr sessionGuid);
            int GetBufferSize(out uint frames);
            int GetStreamLatency(out long latency);
            int GetCurrentPadding(out uint padding);
            int IsFormatSupported(int shareMode, IntPtr format, out IntPtr closest);
            int GetMixFormat(out IntPtr format);
            int GetDevicePeriod(out long def, out long min);
            int Start();
            int Stop();
            int Reset();
            int SetEventHandle(IntPtr h);
            int GetService(ref Guid iid, out IntPtr service);
        }

        [ComImport, Guid("F294ACFC-3146-4483-A7BF-ADDCA7C260E2"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
        interface IAudioRenderClient
        {
            int GetBuffer(uint frames, out IntPtr data);
            int ReleaseBuffer(uint frames, uint flags);
        }

        [DllImport("ole32.dll")] static extern int CoInitializeEx(IntPtr reserved, int coInit);
        [DllImport("ole32.dll")] static extern int CoCreateInstance(ref Guid clsid, IntPtr outer, int clsCtx, ref Guid iid, out IntPtr obj);

        /// <summary>在 endpointId 上播 seconds 秒 440Hz，返回是否成功。</summary>
        public static bool Play(string endpointId, double seconds, int freq = 440)
        {
            try
            {
                CoInitializeEx(IntPtr.Zero, 0);
                Guid clsid = new Guid("BCDE0395-E52F-467C-8E3D-C4579291692E");
                Guid iidEnum = new Guid("A95664D2-9614-4F35-A746-DE8DB63617E6");
                IntPtr pEnum;
                if (CoCreateInstance(ref clsid, IntPtr.Zero, 1, ref iidEnum, out pEnum) != 0) return false;
                var en = (IMMDeviceEnumerator)Marshal.GetObjectForIUnknown(pEnum);
                Marshal.Release(pEnum);

                IntPtr pDev;
                int hr = string.IsNullOrEmpty(endpointId)
                    ? en.GetDefaultAudioEndpoint(0, 0, out pDev)
                    : en.GetDevice(endpointId, out pDev);
                if (hr != 0 || pDev == IntPtr.Zero) { Diag.Say("  tone: 打不开端点 " + hr); return false; }
                var dev = (IMMDevice)Marshal.GetObjectForIUnknown(pDev);
                Marshal.Release(pDev);

                Guid iidClient = new Guid("1CB9AD4C-DBFA-4C32-B178-C2F568A703B2");
                object o;
                dev.Activate(ref iidClient, 23, IntPtr.Zero, out o);
                var client = (IAudioClient)o;

                IntPtr fmt;
                client.GetMixFormat(out fmt);
                byte[] fb = new byte[64];
                Marshal.Copy(fmt, fb, 0, 64);
                int tag = BitConverter.ToUInt16(fb, 0);
                int ch = BitConverter.ToUInt16(fb, 2);
                int rate = BitConverter.ToInt32(fb, 4);
                int bits = BitConverter.ToUInt16(fb, 14);
                int realTag = tag;
                if (tag == 0xFFFE) realTag = BitConverter.ToUInt16(fb, 24);
                bool isFloat = realTag == 3;
                Diag.Say("  tone: " + rate + "Hz " + ch + "ch " + bits + "bit " + (isFloat ? "float" : "pcm"));

                if (client.Initialize(0, 0, 0, 0, fmt, IntPtr.Zero) != 0) { Diag.Say("  tone: Initialize 失败"); return false; }

                uint bufFrames;
                client.GetBufferSize(out bufFrames);
                Guid iidRender = new Guid("F294ACFC-3146-4483-A7BF-ADDCA7C260E2");
                IntPtr pRender;
                client.GetService(ref iidRender, out pRender);
                var render = (IAudioRenderClient)Marshal.GetObjectForIUnknown(pRender);
                Marshal.Release(pRender);

                client.Start();
                int total = (int)(seconds * rate);
                int done = 0;
                double phase = 0, step = 2 * Math.PI * freq / rate;
                byte[] block = null;
                while (done < total)
                {
                    uint pad;
                    client.GetCurrentPadding(out pad);
                    uint free = bufFrames - pad;
                    if (free == 0) { Thread.Sleep(3); continue; }
                    int n = (int)Math.Min(free, total - done);
                    IntPtr p;
                    if (render.GetBuffer((uint)n, out p) != 0) break;
                    int frameBytes = ch * (bits / 8);
                    block = new byte[n * frameBytes];
                    for (int i = 0; i < n; i++)
                    {
                        double v = Math.Sin(phase) * 0.15;
                        phase += step;
                        if (isFloat)
                        {
                            float f = (float)v;
                            byte[] bb = BitConverter.GetBytes(f);
                            for (int c = 0; c < ch; c++)
                                Buffer.BlockCopy(bb, 0, block, i * frameBytes + c * 4, 4);
                        }
                        else
                        {
                            short s = (short)(v * 32767);
                            byte[] bb = BitConverter.GetBytes(s);
                            for (int c = 0; c < ch; c++)
                                Buffer.BlockCopy(bb, 0, block, i * frameBytes + c * (bits / 8), bits / 8);
                        }
                    }
                    Marshal.Copy(block, 0, p, block.Length);
                    render.ReleaseBuffer((uint)n, 0);
                    done += n;
                    Thread.Sleep(10);
                }
                client.Stop();
                Diag.Say("  tone: 播放完成");
                return true;
            }
            catch (Exception ex)
            {
                Diag.Say("  tone 异常: " + ex.Message);
                return false;
            }
        }
    }
}
