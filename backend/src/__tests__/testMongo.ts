let counter = 0

/**
 * A test database on the TEST_MONGO server (a local mongod by default). Jest reloads this module for
 * every test file, so files that run in the same worker share one database (dropMongo empties it)
 */
export const testMongoUri = () =>
  `${(process.env.TEST_MONGO || 'mongodb://127.0.0.1:27017').replace(
    /\/$/,
    ''
  )}/todorant_test_${process.pid}_${counter++}`
