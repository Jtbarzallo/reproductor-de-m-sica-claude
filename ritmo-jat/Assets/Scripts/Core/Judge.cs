using System;

namespace RitmoJat
{
    public enum Judgement { Perfect, Good, Miss }

    /// Reglas de juicio puras: se pueden probar sin Unity.
    public static class Judge
    {
        public const double PerfectWindow = 0.045;
        public const double GoodWindow    = 0.100;
        public const double MissWindow    = 0.150;

        /// Devuelve true si el golpe cae dentro de la ventana de Good o Perfect.
        /// deltaSeconds = momento del golpe − momento de la nota.
        public static bool TryClassify(double deltaSeconds, out Judgement judgement)
        {
            double d = Math.Abs(deltaSeconds);
            if (d <= PerfectWindow) { judgement = Judgement.Perfect; return true; }
            if (d <= GoodWindow)    { judgement = Judgement.Good;    return true; }
            judgement = Judgement.Miss;
            return false;
        }
    }
}
