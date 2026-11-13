#include <QTest>

#include <QSignalSpy>
#include <QSqlDatabase>
#include <QSqlQuery>
#include <QTemporaryDir>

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
        model.updateProgress(id, 2, 11);

        const QModelIndex index = model.index(0, 0);
        QCOMPARE(model.data(index, LibraryModel::LastChunkIndexRole).toInt(), 2);
        QCOMPARE(model.data(index, LibraryModel::LastCharOffsetRole).toInt(), 11);
    }

    void addSessionDefaultsLastCharOffsetToUnsaved()
    {
        LibraryModel model(QStringLiteral(":memory:"), QStringLiteral("test-default-char-offset"));
        model.addSession(QStringLiteral("Title"), QStringLiteral("some words here"));

        const QModelIndex index = model.index(0, 0);
        QCOMPARE(model.data(index, LibraryModel::LastCharOffsetRole).toInt(), -1);
    }

    void updateProgressEmitsDataChangedForBothRoles()
    {
        LibraryModel model(QStringLiteral(":memory:"), QStringLiteral("test-update-progress-signal"));
        const qint64 id = model.addSession(QStringLiteral("Title"), QStringLiteral("some words here"));

        QSignalSpy spy(&model, &LibraryModel::dataChanged);
        model.updateProgress(id, 2, 11);
        QCOMPARE(spy.count(), 1);
        const QVector<int> roles = spy.at(0).at(2).value<QVector<int>>();
        QVERIFY(roles.contains(LibraryModel::LastChunkIndexRole));
        QVERIFY(roles.contains(LibraryModel::LastCharOffsetRole));
    }

    void sessionByIdReturnsRowContent()
    {
        LibraryModel model(QStringLiteral(":memory:"), QStringLiteral("test-session-by-id"));
        const qint64 id = model.addSession(QStringLiteral("Doc"), QStringLiteral("one two three"),
                                           QStringLiteral("https://x.test"));
        model.updateProgress(id, 1, 4);

        const QVariantMap row = model.sessionById(id);
        QCOMPARE(row.value(QStringLiteral("title")).toString(), QStringLiteral("Doc"));
        QCOMPARE(row.value(QStringLiteral("text")).toString(), QStringLiteral("one two three"));
        QCOMPARE(row.value(QStringLiteral("sourceUrl")).toString(), QStringLiteral("https://x.test"));
        QCOMPARE(row.value(QStringLiteral("lastChunkIndex")).toInt(), 1);
        QCOMPARE(row.value(QStringLiteral("lastCharOffset")).toInt(), 4);
    }

    void sessionByIdIsEmptyForUnknownId()
    {
        LibraryModel model(QStringLiteral(":memory:"), QStringLiteral("test-session-by-id-missing"));
        model.addSession(QStringLiteral("A"), QStringLiteral("text"));
        QVERIFY(model.sessionById(999999).isEmpty());
    }

    void chaptersJsonAndFirstChapterStartWordPersistAndExposeViaRoles()
    {
        LibraryModel model(QStringLiteral(":memory:"), QStringLiteral("test-chapters-roles"));
        const QString json = QStringLiteral("[{\"title\":\"I\",\"startWord\":0},{\"title\":\"II\",\"startWord\":90}]");
        const qint64 id = model.addSession(QStringLiteral("Book"), QStringLiteral("one two three four"),
                                           QString(), json, 42);

        const QModelIndex index = model.index(0, 0);
        QCOMPARE(model.data(index, LibraryModel::ChaptersRole).toString(), json);
        QCOMPARE(model.data(index, LibraryModel::FirstChapterStartWordRole).toInt(), 42);

        const QVariantMap row = model.sessionById(id);
        QCOMPARE(row.value(QStringLiteral("chaptersJson")).toString(), json);
        QCOMPARE(row.value(QStringLiteral("firstChapterStartWord")).toInt(), 42);
    }

    void migratesADatabaseThatPredatesTheChapterColumns()
    {
        QTemporaryDir dir;
        QVERIFY(dir.isValid());
        const QString path = dir.filePath(QStringLiteral("library.sqlite"));

        {
            QSqlDatabase db = QSqlDatabase::addDatabase(QStringLiteral("QSQLITE"),
                                                       QStringLiteral("test-premigration-setup"));
            db.setDatabaseName(path);
            QVERIFY(db.open());
            QSqlQuery query(db);
            QVERIFY(query.exec(QStringLiteral(
                "CREATE TABLE reading_sessions ("
                "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                "title TEXT NOT NULL, sourceUrl TEXT, text TEXT NOT NULL,"
                "createdAtEpochMillis INTEGER NOT NULL,"
                "lastChunkIndex INTEGER NOT NULL DEFAULT 0)")));
            QVERIFY(query.exec(QStringLiteral(
                "INSERT INTO reading_sessions (title, sourceUrl, text, createdAtEpochMillis, lastChunkIndex) "
                "VALUES ('Old', '', 'legacy body text', 1000, 3)")));
            db.close();
        }
        QSqlDatabase::removeDatabase(QStringLiteral("test-premigration-setup"));

        LibraryModel model(path, QStringLiteral("test-premigration"));
        QCOMPARE(model.rowCount(), 1);
        const QModelIndex index = model.index(0, 0);
        QCOMPARE(model.data(index, LibraryModel::TitleRole).toString(), QStringLiteral("Old"));
        QCOMPARE(model.data(index, LibraryModel::LastChunkIndexRole).toInt(), 3);
        QCOMPARE(model.data(index, LibraryModel::ChaptersRole).toString(), QString());
        QCOMPARE(model.data(index, LibraryModel::FirstChapterStartWordRole).toInt(), 0);
        // A row saved before lastCharOffset existed must read back as -1 (not
        // 0, which would misread as "resume at the very start of the text")
        // so LibraryPage.qml's fallback to the legacy chunk-index resume path
        // actually engages for it.
        QCOMPARE(model.data(index, LibraryModel::LastCharOffsetRole).toInt(), -1);

        const qint64 id = model.addSession(QStringLiteral("New"), QStringLiteral("fresh text"),
                                           QString(), QStringLiteral("[]"), 7);
        QVERIFY(id > 0);
        QCOMPARE(model.sessionById(id).value(QStringLiteral("firstChapterStartWord")).toInt(), 7);
    }

    void removeByIdDeletesOnlyThatSession()
    {
        LibraryModel model(QStringLiteral(":memory:"), QStringLiteral("removeById"));
        const qint64 a = model.addSession(QStringLiteral("A"), QStringLiteral("alpha text"));
        const qint64 b = model.addSession(QStringLiteral("B"), QStringLiteral("beta text"));
        QCOMPARE(model.rowCount(), 2);
        model.removeById(a);
        QCOMPARE(model.rowCount(), 1);
        QVERIFY(model.sessionById(a).isEmpty());
        QCOMPARE(model.sessionById(b).value(QStringLiteral("title")).toString(), QStringLiteral("B"));
        model.removeById(12345); // unknown id: no-op
        QCOMPARE(model.rowCount(), 1);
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
