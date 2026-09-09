#include <QTest>

#include "LibraryModel.h"

class LibraryModelTest : public QObject
{
    Q_OBJECT

private slots:
    void addSessionAppearsInTheModel()
    {
        LibraryModel model(QStringLiteral(":memory:"), QStringLiteral("test-add-session"));
        QCOMPARE(model.rowCount(), 0);

        const qint64 id = model.addSession(QStringLiteral("My Article"), QStringLiteral("hello world"), QStringLiteral("https://example.com"));
        QVERIFY(id > 0);
        QCOMPARE(model.rowCount(), 1);

        const QModelIndex index = model.index(0, 0);
        QCOMPARE(model.data(index, LibraryModel::TitleRole).toString(), QStringLiteral("My Article"));
        QCOMPARE(model.data(index, LibraryModel::TextRole).toString(), QStringLiteral("hello world"));
        QCOMPARE(model.data(index, LibraryModel::SourceUrlRole).toString(), QStringLiteral("https://example.com"));
        QCOMPARE(model.data(index, LibraryModel::WordCountRole).toInt(), 2);
    }

    void updateProgressPersists()
    {
        LibraryModel model(QStringLiteral(":memory:"), QStringLiteral("test-update-progress"));
        const qint64 id = model.addSession(QStringLiteral("Title"), QStringLiteral("some words here"));
        model.updateProgress(id, 2);

        const QModelIndex index = model.index(0, 0);
        QCOMPARE(model.data(index, LibraryModel::LastChunkIndexRole).toInt(), 2);
    }

    void sessionByIdReturnsRowContent()
    {
        LibraryModel model(QStringLiteral(":memory:"), QStringLiteral("test-session-by-id"));
        const qint64 id = model.addSession(QStringLiteral("Doc"), QStringLiteral("one two three"),
                                           QStringLiteral("https://x.test"));
        model.updateProgress(id, 1);

        const QVariantMap row = model.sessionById(id);
        QCOMPARE(row.value(QStringLiteral("title")).toString(), QStringLiteral("Doc"));
        QCOMPARE(row.value(QStringLiteral("text")).toString(), QStringLiteral("one two three"));
        QCOMPARE(row.value(QStringLiteral("sourceUrl")).toString(), QStringLiteral("https://x.test"));
        QCOMPARE(row.value(QStringLiteral("lastChunkIndex")).toInt(), 1);
    }

    void sessionByIdIsEmptyForUnknownId()
    {
        LibraryModel model(QStringLiteral(":memory:"), QStringLiteral("test-session-by-id-missing"));
        model.addSession(QStringLiteral("A"), QStringLiteral("text"));
        QVERIFY(model.sessionById(999999).isEmpty());
    }

    void removeAtDeletesTheRow()
    {
        LibraryModel model(QStringLiteral(":memory:"), QStringLiteral("test-remove-at"));
        model.addSession(QStringLiteral("A"), QStringLiteral("text a"));
        model.addSession(QStringLiteral("B"), QStringLiteral("text b"));
        QCOMPARE(model.rowCount(), 2);

        model.removeAt(0);
        QCOMPARE(model.rowCount(), 1);
    }

    void newestSessionsSortFirst()
    {
        LibraryModel model(QStringLiteral(":memory:"), QStringLiteral("test-sort-order"));
        model.addSession(QStringLiteral("First"), QStringLiteral("a"));
        QTest::qWait(5); // ensure a strictly later createdAtEpochMillis
        model.addSession(QStringLiteral("Second"), QStringLiteral("b"));

        QCOMPARE(model.data(model.index(0, 0), LibraryModel::TitleRole).toString(), QStringLiteral("Second"));
        QCOMPARE(model.data(model.index(1, 0), LibraryModel::TitleRole).toString(), QStringLiteral("First"));
    }
};

QTEST_GUILESS_MAIN(LibraryModelTest)
#include "LibraryModelTest.moc"
