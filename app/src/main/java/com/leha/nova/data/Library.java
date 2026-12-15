package com.leha.nova.data;

import androidx.room.*;
import java.util.List;

@Database(entities = Library.Page.class, version = 1, exportSchema = false)
public abstract class Library extends RoomDatabase {
    @Entity(tableName = "pages", indices = {@Index("folder")})
    public static class Page {
        @PrimaryKey(autoGenerate = true) public long id;
        public String title = "", url = "", folder = "", tags = "", note = "";
        public long changed;
    }

    public static class FolderCount {
        public String folder;
        public int total;
    }

    @Dao public interface Pages {
        @Query("SELECT folder, COUNT(*) AS total FROM pages GROUP BY folder ORDER BY MAX(changed) DESC")
        List<FolderCount> counts();
        @Query("SELECT * FROM pages ORDER BY changed DESC") List<Page> all();
        @Insert(onConflict = OnConflictStrategy.REPLACE) void save(Page page);
        @Delete void remove(Page page);
        @Query("DELETE FROM pages") void clear();
    }
    public abstract Pages pages();
}
