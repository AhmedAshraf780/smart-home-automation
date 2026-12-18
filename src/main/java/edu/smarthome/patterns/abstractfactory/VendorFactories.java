package edu.smarthome.patterns.abstractfactory;

public final class VendorFactories {

  private VendorFactories() {}

  public static DeviceFactory forVendor(String vendor) {
    if ("Vendor A".equalsIgnoreCase(vendor)) return new VendorAFactory();
    if ("Vendor B".equalsIgnoreCase(vendor)) return new VendorBFactory();
    throw new IllegalArgumentException("Unsupported device vendor");
  }
}
