using UnityEngine;

namespace RitmoJat
{
    /// Único reloj del juego. Sale del reloj de audio (dspTime), no de los frames.
    [RequireComponent(typeof(AudioSource))]
    public class SongClock : MonoBehaviour
    {
        [SerializeField] private AudioSource music;

        [Tooltip("Retraso de entrada del jugador en segundos. Positivo = el jugador toca tarde; los golpes se juzgan compensando ese retraso.")]
        [SerializeField] private float calibrationOffset;

        [Tooltip("Margen para que el audio arranque limpio.")]
        [SerializeField] private double startDelay = 0.5;

        private double dspStart;
        private bool playing;

        /// Tiempo de la canción según el audio, sin calibrar (para lo que se ve).
        public double SongTime { get; private set; }

        /// Tiempo usado para juzgar golpes: compensa el retraso de entrada.
        public double JudgeTime { get { return SongTime - calibrationOffset; } }

        public float CalibrationOffset
        {
            get { return calibrationOffset; }
            set { calibrationOffset = value; }
        }

        public bool IsPlaying { get { return playing; } }

        private void Awake()
        {
            if (music == null) music = GetComponent<AudioSource>();
        }

        public void Play()
        {
            dspStart = AudioSettings.dspTime + startDelay;
            music.PlayScheduled(dspStart);
            playing = true;
        }

        public void Stop()
        {
            music.Stop();
            playing = false;
        }

        private void Update()
        {
            if (!playing) return;
            SongTime = AudioSettings.dspTime - dspStart;
        }
    }
}
