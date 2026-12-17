export interface Address {
  firstName: string;
  lastName: string;
  email: string;
  street: string;
  country: string;
  state: string;
  city: string;
  postcode: string;
  phone: string;
}

export function defaultUsAddress(firstName: string, lastName: string, email: string): Address {
  return {
    firstName,
    lastName,
    email,
    street: '123 Test Street',
    country: 'United States',
    state: 'California',
    city: 'Los Angeles',
    postcode: '90001',
    phone: '5551234567',
  };
}
