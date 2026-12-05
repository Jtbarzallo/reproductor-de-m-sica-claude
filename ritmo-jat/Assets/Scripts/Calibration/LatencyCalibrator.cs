using System.Collections.Generic;
using UnityEngine;

namespace RitmoJat
{
    /// Hace sonar clics a intervalos fijos y mide dónde cae cada toque del jugador.
    /// Aplica la mediana al SongClock.CalibrationOffset.
    public class LatencyCalibrator : MonoBehaviour
    {
        [SerializeField] private SongClock clock;
        [SerializeField] private AudioSource clickSource;
        [SerializeField] private float interval = 0.5f;
        [SerializeField] private int clicks = 16;
        [SerializeField] private KeyCode tapKey = KeyCode.Space;

        public const int MinimumTaps = 4;

        private readonly List<double> errors = new List<double>();
        private double firstClick;
        private bool running;

        /// Último resultado en segundos (positivo = el jugador toca tarde).
        public float LastResult { get; private set; }
        public bool HasResult { get; private set; }

        public void Begin()
        {
            errors.Clear();
            HasResult = false;
            firstClick = AudioSettings.dspTime + 1.0;
            for (int i = 0; i < clicks; i++)
                clickSource.PlayScheduled(firstClick + i * interval);
            running = true;
        }

        private void Update()
        {
            if (!running) return;

            if (Input.GetKeyDown(tapKey))
            {
                double t = AudioSettings.dspTime;
                int k = Mathf.RoundToInt((float)((t - firstClick) / interval));
                double err = t - (firstClick + k * interval);
                if (System.Math.Abs(err) < interval / 2) errors.Add(err);   // descarta toques lejos de cualquier clic
            }

            if (AudioSettings.dspTime > firstClick + clicks * interval + 0.5) Finish();
        }

        private void Finish()
        {
            running = false;
            if (errors.Count < MinimumTaps) return;

            errors.Sort();
            double median = errors[errors.Count / 2];
            clock.CalibrationOffset = (float)median;
            LastResult = (float)median;
            HasResult = true;
        }
    }
}
