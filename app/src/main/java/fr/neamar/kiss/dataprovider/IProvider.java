package fr.neamar.kiss.dataprovider;

import androidx.annotation.Nullable;

import java.util.List;

import fr.neamar.kiss.pojo.Pojo;
import fr.neamar.kiss.searcher.Searcher;

/**
 * Public interface exposed by every KISS data provider
 */
public interface IProvider<T extends Pojo> {

    /**
     * Post search results for the given query string to the searcher
     *
     * @param query    Some string query (usually provided by an user)
     * @param searcher The receiver of results
     */
    void requestResults(String query, Searcher searcher);

    /**
     * Reload the data stored in this provider
     * <p>
     * MainActivity will be notified with LOAD_OVER once the reload is complete. The data provider
     * will stay usable (using it's old data) during the reload.
     */
    void reload(ReloadFilter filter);

    default void reload() {
        reload(null);
    }

    /**
     * Indicate whether this provider has already loaded it's data
     * <p>
     * If this method returns `false` then MainActivity will be notified with
     * LOAD_OVER when the provider is ready.
     *
     * @return Is the provider ready to process search results?
     */
    boolean isLoaded();

    /**
     * Tells whether or not this provider may be able to find the pojo with
     * specified id
     *
     * @param id id we're looking for
     * @return true if the provider can handle the query ; does not guarantee it
     * will!
     */
    boolean mayFindById(String id);

    /**
     * Try to find a record by its id
     *
     * @param id id we're looking for
     * @return null if not found
     */
    @Nullable
    Pojo findById(String id);

    /**
     * Get a list of all pojos, do not modify this list!
     *
     * @return
     */
    List<T> getPojos();
}
