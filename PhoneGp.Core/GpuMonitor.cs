using System;
using System.Collections.Generic;
using System.Globalization;
using System.Runtime.InteropServices;
using System.Text.RegularExpressions;

namespace PhoneGP.Core
{
    /// <summary>读 Windows 性能计数器里的 GPU 3D 引擎占用（整卡，按引擎取最大值）。</summary>
    internal static class GpuMonitor
    {
        [DllImport("pdh.dll", CharSet = CharSet.Unicode)]
        static extern uint PdhOpenQuery(string dataSource, IntPtr userData, out IntPtr query);

        [DllImport("pdh.dll", CharSet = CharSet.Unicode)]
        static extern uint PdhAddEnglishCounter(IntPtr query, string path, IntPtr userData, out IntPtr counter);

        [DllImport("pdh.dll")]
        static extern uint PdhCollectQueryData(IntPtr query);

        [DllImport("pdh.dll", CharSet = CharSet.Unicode)]
        static extern uint PdhGetFormattedCounterArray(IntPtr counter, uint format, ref uint bufferSize, out uint itemCount, IntPtr buffer);

        [DllImport("pdh.dll")]
        static extern uint PdhCloseQuery(IntPtr query);

        [StructLayout(LayoutKind.Sequential)]
        struct FmtValue { public uint Status; public double Value; }

        [StructLayout(LayoutKind.Sequential)]
        struct FmtItem { public IntPtr Name; public FmtValue Value; }

        const uint PDH_FMT_DOUBLE = 0x00000200;

        static IntPtr _query = IntPtr.Zero;
        static IntPtr _counter = IntPtr.Zero;
        static bool _ready;
        static readonly Regex EngKey = new Regex(@"luid_(0x[0-9a-fA-F]+_0x[0-9a-fA-F]+)_phys_(\d+)_eng_(\d+)", RegexOptions.Compiled);

        static bool Init()
        {
            if (_ready) return true;
            try
            {
                if (PdhOpenQuery(null, IntPtr.Zero, out _query) != 0) return false;
                if (PdhAddEnglishCounter(_query, @"\GPU Engine(*)\Utilization Percentage", IntPtr.Zero, out _counter) != 0) return false;
                PdhCollectQueryData(_query);
                _ready = true;
                return true;
            }
            catch { return false; }
        }

        /// <summary>返回 0~100 的整卡 3D 占用；失败返回 -1。</summary>
        public static double Read()
        {
            if (!Init()) return -1;
            try
            {
                if (PdhCollectQueryData(_query) != 0) return -1;
                uint size = 0, count = 0;
                uint r = PdhGetFormattedCounterArray(_counter, PDH_FMT_DOUBLE, ref size, out count, IntPtr.Zero);
                if (r != 0x800007D2) return -1;              // PDH_MORE_DATA
                IntPtr buf = Marshal.AllocHGlobal((int)size);
                try
                {
                    r = PdhGetFormattedCounterArray(_counter, PDH_FMT_DOUBLE, ref size, out count, buf);
                    if (r != 0) return -1;
                    int itemSize = Marshal.SizeOf(typeof(FmtItem));
                    var perEng = new Dictionary<string, double>();
                    for (uint i = 0; i < count; i++)
                    {
                        IntPtr p = new IntPtr(buf.ToInt64() + (long)i * itemSize);
                        FmtItem it = (FmtItem)Marshal.PtrToStructure(p, typeof(FmtItem));
                        if (it.Name == IntPtr.Zero) continue;
                        string name = Marshal.PtrToStringUni(it.Name);
                        if (name == null || name.IndexOf("engtype_3d", StringComparison.OrdinalIgnoreCase) < 0) continue;
                        Match m = EngKey.Match(name);
                        if (!m.Success) continue;
                        string key = m.Groups[1].Value + "_" + m.Groups[2].Value + "_" + m.Groups[3].Value;
                        double v = it.Value.Value;
                        if (v < 0 || double.IsNaN(v)) v = 0;
                        perEng[key] = perEng.TryGetValue(key, out double old) ? old + v : v;
                    }
                    double max = -1;
                    foreach (var kv in perEng) if (kv.Value > max) max = kv.Value;
                    return max < 0 ? 0 : Math.Min(100, max);
                }
                finally { Marshal.FreeHGlobal(buf); }
            }
            catch { return -1; }
        }
    }
}
