#include <QTest>

#include "ArticleExtractor.h"

namespace {
const QString kSamplePage = QStringLiteral(R"HTML(
<html>
  <head><title>A Great Article</title></head>
  <body>
    <nav><a href="/">Home</a><a href="/about">About</a></nav>
    <header><h1>Site Header</h1></header>
    <div class="sidebar">
      <p>Subscribe now!</p>
      <p>Buy our stuff today, click here for a deal.</p>
    </div>
    <article>
      <p>This is the first real paragraph of the article and it is reasonably long so it scores well.</p>
      <p>This is the second real paragraph, continuing the story with plenty of substantive text content.</p>
      <p>A third paragraph wraps up the article with a satisfying and equally lengthy conclusion.</p>
    </article>
    <footer>Copyright 2026</footer>
    <script>trackPageView();</script>
  </body>
</html>
)HTML");
} // namespace

class ArticleExtractorTest : public QObject
{
    Q_OBJECT

private slots:
    void extractsTheTitle()
    {
        const auto result = ArticleExtractor::extract(kSamplePage);
        QCOMPARE(result.title, QStringLiteral("A Great Article"));
    }

    void picksTheContainerWithTheMostSubstantialParagraphText()
    {
        const auto result = ArticleExtractor::extract(kSamplePage);
        QVERIFY(result.text.contains(QStringLiteral("first real paragraph")));
        QVERIFY(result.text.contains(QStringLiteral("second real paragraph")));
        QVERIFY(result.text.contains(QStringLiteral("third paragraph")));
    }

    void excludesShortSidebarAndNavNoise()
    {
        const auto result = ArticleExtractor::extract(kSamplePage);
        QVERIFY(!result.text.contains(QStringLiteral("Subscribe now")));
        QVERIFY(!result.text.contains(QStringLiteral("Home")));
    }

    void stripsScriptContentsEntirely()
    {
        const auto result = ArticleExtractor::extract(kSamplePage);
        QVERIFY(!result.text.contains(QStringLiteral("trackPageView")));
    }

    void fallsBackGracefullyOnAPageWithNoParagraphs()
    {
        const auto result =
            ArticleExtractor::extract(QStringLiteral("<html><body><div>Just some text, no paragraph tags.</div></body></html>"));
        QVERIFY(result.text.contains(QStringLiteral("Just some text")));
    }
};

QTEST_GUILESS_MAIN(ArticleExtractorTest)
#include "ArticleExtractorTest.moc"
