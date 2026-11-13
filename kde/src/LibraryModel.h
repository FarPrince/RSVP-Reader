#pragma once

#include <QAbstractListModel>
#include <QList>
#include <QSqlDatabase>
#include <QString>
#include <QVariantMap>

#include "ReadingSession.h"

/**
 * Reading history/library, backed by a SQLite database via QtSql and exposed
 * as a QAbstractListModel for QML's ListView.
 */
class LibraryModel : public QAbstractListModel
{
    Q_OBJECT
public:
    enum Roles {
        IdRole = Qt::UserRole + 1,
        TitleRole,
        SourceUrlRole,
        TextRole,
        WordCountRole,
        LastChunkIndexRole,
        ChaptersRole,             // raw JSON array string; QML JSON.parse()s it
        FirstChapterStartWordRole,
        LastCharOffsetRole,       // -1 = not yet saved with a char offset (pre-migration row)
    };
    Q_ENUM(Roles)

    /** `databasePath` may be a filesystem path or ":memory:" (used by tests). A
     *  unique `connectionName` is required because QSqlDatabase connections are
     *  process-global and multiple LibraryModel instances (e.g. across tests)
     *  must not collide. */
    explicit LibraryModel(const QString &databasePath, const QString &connectionName, QObject *parent = nullptr);
    ~LibraryModel() override;

    int rowCount(const QModelIndex &parent = QModelIndex()) const override;
    QVariant data(const QModelIndex &index, int role) const override;
    QHash<int, QByteArray> roleNames() const override;

    Q_INVOKABLE qint64 addSession(const QString &title, const QString &text,
                                  const QString &sourceUrl = QString(),
                                  const QString &chaptersJson = QString(),
                                  int firstChapterStartWord = 0);
    /** `charOffset` is the chunk-size-independent position (RsvpEngine::
     *  currentCharOffset) to resume via seekToCharOffset(); `chunkIndex` is
     *  kept only as a legacy fallback for rows saved before this existed. */
    Q_INVOKABLE void updateProgress(qint64 id, int chunkIndex, int charOffset);
    Q_INVOKABLE void removeAt(int row);
    /** Deletes the session with this id (no-op if there is none). The library
     *  hides a row first and calls this only once its Undo snackbar expires. */
    Q_INVOKABLE void removeById(qint64 id);
    /** {id, title, sourceUrl, text, lastChunkIndex, chaptersJson,
     *  firstChapterStartWord} for `id`, or an empty map if there is no such
     *  session. Used to resume the last read on launch. */
    Q_INVOKABLE QVariantMap sessionById(qint64 id) const;
    ReadingSession sessionAt(int row) const;

private:
    void ensureSchema();
    void reload();

    QSqlDatabase m_db;
    QString m_connectionName;
    QList<ReadingSession> m_sessions;
};
