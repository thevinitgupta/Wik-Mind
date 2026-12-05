import { FolderNotchOpenIcon, HouseIcon } from "@phosphor-icons/react";

export interface SidebarItem {
  title: string;
  href: string;
  icon: React.ElementType;
}

export const sidebarItems: SidebarItem[] = [
  {
    title: "Home",
    href: "/dashboard",
    icon: HouseIcon,
  },
  {
    title: "My Workspaces",
    href: "/dashboard/workspaces",
    icon: FolderNotchOpenIcon,
  },
];