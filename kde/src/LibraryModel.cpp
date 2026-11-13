#include "LibraryModel.h"

#include <QDateTime>
#include <QDebug>
#include <QSet>
#include <QSqlError>
#include <QSqlQuery>

LibraryModel::LibraryModel(const QString &databasePath, const QString &connectionName, QObject *parent)
    : QAbstractListModel(parent)
    , m_connectionName(connectionName)
{
    m_db = QSqlDatabase::addDatabase(QStringLiteral("QSQLITE"), m_connectionName);
    m_db.setDatabaseName(databasePath);
    if (!m_db.open()) {
        qWarning() << "LibraryModel: failed to open database" << databasePath << m_db.lastError().text();
    }
    ensureSchema();
    reload();
}

LibraryModel::~LibraryModel()
{
    m_sessions.clear();
    m_db.close();
    m_db = QSqlDatabase();
    QSqlDatabase::removeDatabase(m_connectionName);
}

void LibraryModel::ensureSchema()
{
    QSqlQuery query(m_db);
    query.exec(QStringLiteral(
        "CREATE TABLE IF NOT EXISTS reading_sessions ("
        "id INTEGER PRIMARY KEY AUTOINCREMENT,"
        "title TEXT NOT NULL,"
        "sourceUrl TEXT,"
        "text TEXT NOT NULL,"
        "createdAtEpochMillis INTEGER NOT NULL,"
        "lastChunkIndex INTEGER NOT NULL DEFAULT 0"
        ")"));

    // Additive migration for databases created before chapter support. SQLite
    // has no "ADD COLUMN IF NOT EXISTS", so PRAGMA table_info is the guard.
    QSet<QString> columns;
    QSqlQuery info(m_db);
    if (info.exec(QStringLiteral("PRAGMA table_info(reading_sessions)"))) {
        while (info.next()) {
            columns.insert(info.value(1).toString());
        }
    }
    // Nullable (like sourceUrl) so the 3-arg addSession overload, which binds a
    // null QString for chaptersJson, doesn't trip a NOT NULL constraint; reload()
    // reads them back through QVariant::toString()/toInt(), which map null to ""/0.
    if (!columns.contains(QStringLiteral("chaptersJson"))) {
        query.exec(QStringLiteral(
            "ALTER TABLE reading_sessions ADD COLUMN chaptersJson TEXT DEFAULT ''"));
    }
    if (!columns.contains(QStringLiteral("firstChapterStartWord"))) {
        query.exec(QStringLiteral(
            "ALTER TABLE reading_sessions ADD COLUMN firstChapterStartWord INTEGER DEFAULT 0"));
    }
    // -1 (not 0) so a resume can tell "no char offset saved yet" (a row from
    // before this column existed, or a session never paused) apart from "the
    // saved position is the very start of the text" -- SQLite backfills every
    // existing row with this DEFAULT immediately, it's not future-inserts-only.
    if (!columns.contains(QStringLiteral("lastCharOffset"))) {
        query.exec(QStringLiteral(
            "ALTER TABLE reading_sessions ADD COLUMN lastCharOffset INTEGER DEFAULT -1"));
    }
}

void LibraryModel::reload()
{
    beginResetModel();
    m_sessions.clear();
    QSqlQuery query(m_db);
    query.exec(QStringLiteral(
        "SELECT id, title, sourceUrl, text, createdAtEpochMillis, lastChunkIndex, "
        "chaptersJson, firstChapterStartWord, lastCharOffset "
        "FROM reading_sessions ORDER BY createdAtEpochMillis DESC"));
    while (query.next()) {
        ReadingSession session;
        session.id = query.value(0).toLongLong();
        session.title = query.value(1).toString();
        session.sourceUrl = query.value(2).toString();
        session.text = query.value(3).toString();
        session.createdAtEpochMillis = query.value(4).toLongLong();
        session.lastChunkIndex = query.value(5).toInt();
        session.chaptersJson = query.value(6).toString();
        session.firstChapterStartWord = query.value(7).toInt();
        // NULL (a row from before this column existed, read back before
        // ensureSchema()'s backfill default applies to it) maps to 0 via
        // QVariant::toInt(), not -1 -- guard explicitly so it still reads as
        // "no char offset saved" rather than "start of text".
        session.lastCharOffset = query.value(8).isNull() ? -1 : query.value(8).toInt();
        m_sessions.append(session);
    }
    endResetModel();
}

int LibraryModel::rowCount(const QModelIndex &parent) const
{
    if (parent.isValid()) {
        return 0;
    }
    return m_sessions.size();
}

QVariant LibraryModel::data(const QModelIndex &index, int role) const
{
    if (!index.isValid() || index.row() < 0 || index.row() >= m_sessions.size()) {
        return {};
    }
    const ReadingSession &session = m_sessions.at(index.row());
    switch (role) {
    case IdRole:
        return session.id;
    case TitleRole:
        return session.title;
    case SourceUrlRole:
        return session.sourceUrl;
    case TextRole:
        return session.text;
    case WordCountRole:
        return session.wordCount();
    case LastChunkIndexRole:
        return session.lastChunkIndex;
    case ChaptersRole:
        return session.chaptersJson;
    case FirstChapterStartWordRole:
        return session.firstChapterStartWord;
    case LastCharOffsetRole:
        return session.lastCharOffset;
    default:
        return {};
    }
}

QHash<int, QByteArray> LibraryModel::roleNames() const
{
    return {
        {IdRole, "id"},
        {TitleRole, "title"},
        {SourceUrlRole, "sourceUrl"},
        {TextRole, "text"},
        {WordCountRole, "wordCount"},
        {LastChunkIndexRole, "lastChunkIndex"},
        {ChaptersRole, "chaptersJson"},
        {FirstChapterStartWordRole, "firstChapterStartWord"},
        {LastCharOffsetRole, "lastCharOffset"},
    };
}

qint64 LibraryModel::addSession(const QString &title, const QString &text, const QString &sourceUrl,
                                const QString &chaptersJson, int firstChapterStartWord)
{
    QSqlQuery query(m_db);
    query.prepare(QStringLiteral(
        "INSERT INTO reading_sessions "
        "(title, sourceUrl, text, createdAtEpochMillis, lastChunkIndex, chaptersJson, firstChapterStartWord, "
        "lastCharOffset) "
        "VALUES (?, ?, ?, ?, 0, ?, ?, -1)"));
    query.addBindValue(title);
    query.addBindValue(sourceUrl);
    query.addBindValue(text);
    query.addBindValue(QDateTime::currentMSecsSinceEpoch());
    query.addBindValue(chaptersJson);
    query.addBindValue(firstChapterStartWord);
    if (!query.exec()) {
        qWarning() << "LibraryModel: insert failed:" << query.lastError().text();
        return -1;
    }
    const qint64 newId = query.lastInsertId().toLongLong();
    reload();
    return newId;
}

void LibraryModel::updateProgress(qint64 id, int chunkIndex, int charOffset)
{
    QSqlQuery query(m_db);
    query.prepare(QStringLiteral(
        "UPDATE reading_sessions SET lastChunkIndex = ?, lastCharOffset = ? WHERE id = ?"));
    query.addBindValue(chunkIndex);
    query.addBindValue(charOffset);
    query.addBindValue(id);
    query.exec();
    for (int i = 0; i < m_sessions.size(); ++i) {
        if (m_sessions.at(i).id == id) {
            m_sessions[i].lastChunkIndex = chunkIndex;
            m_sessions[i].lastCharOffset = charOffset;
            // Without this, a ListView bound to this model (LibraryPage's is a
            // persistent instance, never recreated on navigation) keeps
            // showing the row's stale progress/percent until the model is
            // fully reloaded (e.g. relaunch) -- QAbstractListModel doesn't
            // poll data(), it only re-queries a row after dataChanged().
            const QModelIndex idx = index(i);
            emit dataChanged(idx, idx, {LastChunkIndexRole, LastCharOffsetRole});
            break;
        }
    }
}

void LibraryModel::removeAt(int row)
{
    if (row < 0 || row >= m_sessions.size()) {
        return;
    }
    const qint64 id = m_sessions.at(row).id;
    QSqlQuery query(m_db);
    query.prepare(QStringLiteral("DELETE FROM reading_sessions WHERE id = ?"));
    query.addBindValue(id);
    query.exec();

    beginRemoveRows(QModelIndex(), row, row);
    m_sessions.removeAt(row);
    endRemoveRows();
}

void LibraryModel::removeById(qint64 id)
{
    for (int i = 0; i < m_sessions.size(); ++i) {
        if (m_sessions.at(i).id == id) {
            removeAt(i);
            return;
        }
    }
}

QVariantMap LibraryModel::sessionById(qint64 id) const
{
    for (const auto &session : m_sessions) {
        if (session.id == id) {
            return {
                {QStringLiteral("id"), session.id},
                {QStringLiteral("title"), session.title},
                {QStringLiteral("sourceUrl"), session.sourceUrl},
                {QStringLiteral("text"), session.text},
                {QStringLiteral("lastChunkIndex"), session.lastChunkIndex},
                {QStringLiteral("chaptersJson"), session.chaptersJson},
                {QStringLiteral("firstChapterStartWord"), session.firstChapterStartWord},
                {QStringLiteral("lastCharOffset"), session.lastCharOffset},
            };
        }
    }
    return {};
}

ReadingSession LibraryModel::sessionAt(int row) const
{
    if (row < 0 || row >= m_sessions.size()) {
        return {};
    }
    return m_sessions.at(row);
}
