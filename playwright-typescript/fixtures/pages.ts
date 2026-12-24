import { test as base, Page } from '@playwright/test';
import { RegistrationPage } from '../pages/RegistrationPage';
import { LoginPage } from '../pages/LoginPage';
import { HomePage } from '../pages/HomePage';
import { ProductDetailsPage } from '../pages/ProductDetailsPage';
import { CartPage } from '../pages/CartPage';
import { CheckoutPage } from '../pages/CheckoutPage';
import { TestGatewayPage } from '../pages/TestGatewayPage';
import { OrderSuccessPage } from '../pages/OrderSuccessPage';
import { CustomerOrdersPage } from '../pages/CustomerOrdersPage';
import { CustomerRmaPage } from '../pages/CustomerRmaPage';
import { AdminLoginPage } from '../pages/AdminLoginPage';
import { AdminOrdersPage } from '../pages/AdminOrdersPage';
import { AdminRmaPage } from '../pages/AdminRmaPage';
import { AdminCartRulePage } from '../pages/AdminCartRulePage';

export const ADMIN_EMAIL = process.env.ADMIN_EMAIL ?? 'admin@example.com';
export const ADMIN_PASSWORD = process.env.ADMIN_PASSWORD ?? 'admin123';

type Pages = {
  registrationPage: RegistrationPage;
  loginPage: LoginPage;
  homePage: HomePage;
  productDetailsPage: ProductDetailsPage;
  cartPage: CartPage;
  checkoutPage: CheckoutPage;
  testGatewayPage: TestGatewayPage;
  orderSuccessPage: OrderSuccessPage;
  customerOrdersPage: CustomerOrdersPage;
  customerRmaPage: CustomerRmaPage;
  /** A fresh browser context, already logged in as admin -- isolated from the storefront session in `page`. */
  adminPage: Page;
  adminOrdersPage: AdminOrdersPage;
  adminRmaPage: AdminRmaPage;
  adminCartRulePage: AdminCartRulePage;
};

export const test = base.extend<Pages>({
  registrationPage: async ({ page }, use) => use(new RegistrationPage(page)),
  loginPage: async ({ page }, use) => use(new LoginPage(page)),
  homePage: async ({ page }, use) => use(new HomePage(page)),
  productDetailsPage: async ({ page }, use) => use(new ProductDetailsPage(page)),
  cartPage: async ({ page }, use) => use(new CartPage(page)),
  checkoutPage: async ({ page }, use) => use(new CheckoutPage(page)),
  testGatewayPage: async ({ page }, use) => use(new TestGatewayPage(page)),
  orderSuccessPage: async ({ page }, use) => use(new OrderSuccessPage(page)),
  customerOrdersPage: async ({ page }, use) => use(new CustomerOrdersPage(page)),
  customerRmaPage: async ({ page }, use) => use(new CustomerRmaPage(page)),

  adminPage: async ({ browser }, use) => {
    const context = await browser.newContext();
    const adminPage = await context.newPage();

    const adminLoginPage = new AdminLoginPage(adminPage);
    await adminLoginPage.open();
    await adminLoginPage.loginAsAdmin(ADMIN_EMAIL, ADMIN_PASSWORD);

    await use(adminPage);
    await context.close();
  },
  adminOrdersPage: async ({ adminPage }, use) => use(new AdminOrdersPage(adminPage)),
  adminRmaPage: async ({ adminPage }, use) => use(new AdminRmaPage(adminPage)),
  adminCartRulePage: async ({ adminPage }, use) => use(new AdminCartRulePage(adminPage)),
});

export { expect } from '@playwright/test';
