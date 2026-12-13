namespace PhoneGP.Core
{
    public class StatSnapshot
    {
        public int Clients;
        public int Fps;
        public int Kbps;
        public long Dropped;
        public string Link = "空闲";
        public int AudioKbps;
        public int AudioRate;       // 实际音频采样率（Hz），0=没开音频
        public string AudioMode = "";   // pcm / aac
        public double Stalled;
        public double TotalMb;

        // ---- 延迟（PC 端查看） ----
        public int PhoneE2eMs;      // 手机端到端：电脑发送 → 手机解码出画面
        public int PhoneNetMs;      // 其中传输+电脑排队
        public int PhoneDecMs;      // 其中手机解码
        public int PhoneRttMs;      // 手机测得的 TCP 往返
        public int PhoneFps;        // 手机端解码帧率
        public int PhoneDrop;       // 手机端丢帧
        public int LatRttMs;        // 电脑探测的 PC→手机 RTT
        public int QueueMs;         // 电脑发送队列等待
        public bool PhoneAlive;     // 手机延迟上报是否在线
    }
}
