package app.sereno.weather.ui.map

/**
 * Names drawn on the map by the app itself, so that they are in the current
 * typeface, sharp at any zoom and above the rain instead of under it.
 * [rank] is the zoom level from which a name appears.
 */
class City(val name: String, val lat: Double, val lon: Double, val rank: Double)

val Cities = listOf(
    City("Roma", 41.90, 12.50, 4.0), City("Milano", 45.46, 9.19, 4.0), City("Napoli", 40.85, 14.27, 5.0), City("Palermo", 38.12, 13.36, 5.0),
    City("Torino", 45.07, 7.69, 6.0), City("Venezia", 45.44, 12.33, 6.0), City("Firenze", 43.77, 11.25, 6.0), City("Bologna", 44.49, 11.34, 7.0),
    City("Genova", 44.41, 8.93, 6.5), City("Bari", 41.12, 16.87, 6.0), City("Cagliari", 39.22, 9.12, 6.0), City("Catania", 37.50, 15.09, 7.0),
    City("Verona", 45.44, 10.99, 7.6), City("Trieste", 45.65, 13.78, 7.0), City("Trento", 46.07, 11.12, 7.4), City("Bolzano", 46.50, 11.35, 7.2),
    City("Aosta", 45.74, 7.32, 7.4), City("Perugia", 43.11, 12.39, 7.2), City("Ancona", 43.62, 13.52, 7.0), City("Pescara", 42.46, 14.21, 7.2),
    City("L'Aquila", 42.35, 13.40, 8.0), City("Campobasso", 41.56, 14.66, 7.6), City("Potenza", 40.64, 15.80, 7.4), City("Reggio Calabria", 38.11, 15.65, 7.0),
    City("Catanzaro", 38.91, 16.59, 7.6), City("Cosenza", 39.30, 16.25, 8.0), City("Lecce", 40.35, 18.17, 7.4), City("Taranto", 40.47, 17.24, 8.0),
    City("Foggia", 41.46, 15.54, 8.0), City("Salerno", 40.68, 14.77, 8.4), City("Sassari", 40.73, 8.56, 7.0), City("Olbia", 40.92, 9.50, 7.8),
    City("Nuoro", 40.32, 9.33, 8.4), City("Messina", 38.19, 15.55, 8.2), City("Siracusa", 37.08, 15.29, 8.2), City("Agrigento", 37.31, 13.58, 8.0),
    City("Trapani", 38.02, 12.51, 8.0), City("Pisa", 43.72, 10.40, 8.0), City("Livorno", 43.55, 10.31, 8.6), City("Siena", 43.32, 11.33, 8.2),
    City("Arezzo", 43.46, 11.88, 8.6), City("Grosseto", 42.76, 11.11, 8.2), City("Viterbo", 42.42, 12.10, 8.4), City("Latina", 41.47, 12.90, 8.6),
    City("Frosinone", 41.64, 13.35, 8.8), City("Rimini", 44.06, 12.57, 7.8), City("Ravenna", 44.42, 12.20, 8.6), City("Ferrara", 44.84, 11.62, 8.4),
    City("Modena", 44.65, 10.93, 8.8), City("Parma", 44.80, 10.33, 8.0), City("Piacenza", 45.05, 9.70, 8.6), City("Reggio Emilia", 44.70, 10.63, 9.2),
    City("Padova", 45.41, 11.88, 8.4), City("Vicenza", 45.55, 11.55, 9.0), City("Treviso", 45.67, 12.24, 8.8), City("Belluno", 46.14, 12.22, 8.4),
    City("Udine", 46.06, 13.24, 7.8), City("Brescia", 45.54, 10.22, 8.2), City("Bergamo", 45.70, 9.67, 8.6), City("Como", 45.81, 9.09, 9.0),
    City("Sondrio", 46.17, 9.87, 8.4), City("Novara", 45.45, 8.62, 8.8), City("Cuneo", 44.39, 7.55, 8.0), City("Alessandria", 44.91, 8.61, 8.6),
    City("Savona", 44.31, 8.48, 8.8), City("La Spezia", 44.10, 9.82, 8.4), City("Imperia", 43.89, 8.03, 8.6), City("Matera", 40.67, 16.60, 8.6),
    City("Benevento", 41.13, 14.78, 9.0), City("Avellino", 40.91, 14.79, 9.4), City("Brindisi", 40.63, 17.94, 8.8), City("Crotone", 39.08, 17.13, 8.4),
    City("Ragusa", 36.93, 14.73, 8.6), City("Teramo", 42.66, 13.70, 8.8), City("Macerata", 43.30, 13.45, 8.8), City("Terni", 42.56, 12.65, 8.6),
    City("Parigi", 48.86, 2.35, 4.0), City("Londra", 51.51, -0.13, 4.0), City("Madrid", 40.42, -3.70, 4.0), City("Barcellona", 41.39, 2.17, 5.0),
    City("Berlino", 52.52, 13.40, 4.0), City("Vienna", 48.21, 16.37, 4.5), City("Monaco", 48.14, 11.58, 5.5), City("Zurigo", 47.37, 8.54, 5.5),
    City("Ginevra", 46.20, 6.14, 6.0), City("Lione", 45.76, 4.84, 5.5), City("Marsiglia", 43.30, 5.37, 5.5), City("Nizza", 43.70, 7.27, 6.0),
    City("Lubiana", 46.06, 14.51, 6.0), City("Zagabria", 45.81, 15.98, 5.5), City("Spalato", 43.51, 16.44, 6.0), City("Sarajevo", 43.86, 18.41, 5.5),
    City("Belgrado", 44.79, 20.45, 5.0), City("Budapest", 47.50, 19.04, 4.5), City("Praga", 50.08, 14.44, 4.5), City("Atene", 37.98, 23.73, 4.0),
    City("Tirana", 41.33, 19.82, 5.5), City("Tunisi", 36.81, 10.18, 5.0), City("Algeri", 36.75, 3.06, 4.0), City("La Valletta", 35.90, 14.51, 6.0),
    City("Ajaccio", 41.93, 8.74, 6.5), City("Bruxelles", 50.85, 4.35, 5.0), City("Amsterdam", 52.37, 4.90, 4.5), City("Lisbona", 38.72, -9.14, 4.0),
    City("Varsavia", 52.23, 21.01, 4.0), City("Bucarest", 44.43, 26.10, 4.0), City("Sofia", 42.70, 23.32, 5.0), City("Copenaghen", 55.68, 12.57, 4.0),
)
