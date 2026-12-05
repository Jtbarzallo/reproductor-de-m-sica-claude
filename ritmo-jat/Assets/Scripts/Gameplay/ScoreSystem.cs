using System;
using UnityEngine;

namespace RitmoJat
{
    /// Puntaje, combo y multiplicador. Solo escucha GameEvents.
    public class ScoreSystem : MonoBehaviour
    {
        public const int PerfectPoints = 100;
        public const int GoodPoints = 50;

        public int Score { get; private set; }
        public int Combo { get; private set; }
        public int MaxCombo { get; private set; }
        public int Perfects { get; private set; }
        public int Goods { get; private set; }
        public int Misses { get; private set; }

        public int Multiplier
        {
            get { return Combo >= 30 ? 4 : Combo >= 20 ? 3 : Combo >= 10 ? 2 : 1; }
        }

        private void OnEnable() { GameEvents.NoteJudged += OnJudged; }
        private void OnDisable() { GameEvents.NoteJudged -= OnJudged; }

        public void Reset()
        {
            Score = Combo = MaxCombo = Perfects = Goods = Misses = 0;
        }

        private void OnJudged(NoteData note, Judgement j)
        {
            switch (j)
            {
                case Judgement.Perfect:
                    Score += PerfectPoints * Multiplier;
                    Combo++;
                    Perfects++;
                    break;
                case Judgement.Good:
                    Score += GoodPoints * Multiplier;
                    Combo++;
                    Goods++;
                    break;
                case Judgement.Miss:
                    Combo = 0;
                    Misses++;
                    break;
            }
            MaxCombo = Math.Max(MaxCombo, Combo);
        }
    }
}
