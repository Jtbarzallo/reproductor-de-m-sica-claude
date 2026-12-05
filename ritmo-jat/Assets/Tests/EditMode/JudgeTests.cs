using NUnit.Framework;
using RitmoJat;

[TestFixture]
public class JudgeTests
{
    [Test]
    public void PerfectInsidePerfectWindow()
    {
        Judgement j;
        Assert.IsTrue(Judge.TryClassify(0.0, out j));
        Assert.AreEqual(Judgement.Perfect, j);
        Assert.IsTrue(Judge.TryClassify(0.045, out j));
        Assert.AreEqual(Judgement.Perfect, j);
    }

    [Test]
    public void GoodBetweenWindows()
    {
        Judgement j;
        Assert.IsTrue(Judge.TryClassify(0.046, out j));
        Assert.AreEqual(Judgement.Good, j);
        Assert.IsTrue(Judge.TryClassify(-0.10, out j));
        Assert.AreEqual(Judgement.Good, j);
    }

    [Test]
    public void OutsideGoodWindowIsNotAHit()
    {
        Judgement j;
        Assert.IsFalse(Judge.TryClassify(0.101, out j));
        Assert.IsFalse(Judge.TryClassify(-0.2, out j));
    }
}
