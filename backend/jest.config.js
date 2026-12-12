module.exports = {
  // A map from regular expressions to module names that allow to stub out resources with a single module
  moduleNameMapper: {
    '@/(.*)': '<rootDir>/src/$1',
  },
  preset: 'ts-jest',
  // Type checking is tsc's job in CI; ts-jest only transpiles
  globals: { 'ts-jest': { isolatedModules: true } },
  testEnvironment: 'node',
  testMatch: ['**/__tests__/**/*.ts?(x)', '**/?(*.)+(spec|test).ts?(x)'],
  testPathIgnorePatterns: ['testUtils', 'v2Harness', 'testMongo'],
}
