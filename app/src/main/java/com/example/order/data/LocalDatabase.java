package com.example.order.data;
@androidx.room.Database(entities={AddressBean.class,CartRow.class},version=2,exportSchema=false)
public abstract class LocalDatabase extends androidx.room.RoomDatabase {
 public abstract LocalDao dao();
 public static final androidx.room.migration.Migration MIGRATION_1_2=new androidx.room.migration.Migration(1,2){
  @Override public void migrate(androidx.sqlite.db.SupportSQLiteDatabase db){
   db.execSQL("CREATE TABLE cart_v2 (shopId INTEGER NOT NULL, foodId INTEGER NOT NULL, quantity INTEGER NOT NULL, updatedAt INTEGER NOT NULL, variantKey TEXT NOT NULL DEFAULT '', skuId INTEGER NOT NULL DEFAULT 0, optionIds TEXT, PRIMARY KEY(shopId,foodId,variantKey))");
   db.execSQL("INSERT INTO cart_v2(shopId,foodId,quantity,updatedAt) SELECT shopId,foodId,quantity,updatedAt FROM cart");
   db.execSQL("DROP TABLE cart");db.execSQL("ALTER TABLE cart_v2 RENAME TO cart");
  }
 };
 private static final java.util.Map<String,LocalDatabase> instances=new java.util.HashMap<>();
 public static synchronized LocalDatabase get(android.content.Context context){
  String user=new com.example.order.api.BusinessApi(context).user();
  LocalDatabase db=instances.get(user);
  if(db==null){db=androidx.room.Room.databaseBuilder(context.getApplicationContext(),LocalDatabase.class,"takeaway-local-"+user+".db").addMigrations(MIGRATION_1_2).build();instances.put(user,db);}
  return db;
 }
 public static final java.util.concurrent.ExecutorService IO=java.util.concurrent.Executors.newSingleThreadExecutor();
}
